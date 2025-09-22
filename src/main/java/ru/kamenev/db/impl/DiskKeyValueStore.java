package ru.kamenev.db.impl;

import org.springframework.beans.factory.DisposableBean;
import ru.kamenev.db.api.KeyValueStore;

import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

public class DiskKeyValueStore implements KeyValueStore, Closeable, DisposableBean {
	private static final int HEADER_MAGIC = 0x6B766C67; // "kvlg"
	private static final int HEADER_VERSION = 1;

	private final Path dataDir;
	private final Path logPath;
	private RandomAccessFile raf;
	private FileChannel channel;
	private final Map<ByteArrayKey, ValuePointer> index = new HashMap<>();
	private volatile boolean closed = false;
	private final boolean forceOnWrite;

	private static final class ByteArrayKey {
		private final byte[] data;
		private final int hashCode;

		ByteArrayKey(byte[] data) {
			this.data = data.clone();
			this.hashCode = java.util.Arrays.hashCode(data);
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) return true;
			if (!(obj instanceof ByteArrayKey)) return false;
			ByteArrayKey other = (ByteArrayKey) obj;
			return java.util.Arrays.equals(this.data, other.data);
		}

		@Override
		public int hashCode() {
			return hashCode;
		}
	}

	private static final class ValuePointer {
		final long position;
		final int length;
		final boolean tombstone;

		ValuePointer(long position, int length, boolean tombstone) {
			this.position = position;
			this.length = length;
			this.tombstone = tombstone;
		}
	}

    public DiskKeyValueStore(String dataDirectory,
                             boolean forceOnEveryWrite) throws IOException {
		this.dataDir = Path.of(dataDirectory);
		Files.createDirectories(dataDir);
		this.logPath = dataDir.resolve("data.log");
		this.forceOnWrite = forceOnEveryWrite;
		openOrCreate();
		rebuildIndex();
	}

	public void openOrCreate() throws IOException {
		boolean exists = Files.exists(logPath);
		raf = new RandomAccessFile(logPath.toFile(), "rw");
		channel = raf.getChannel();
		if (!exists || channel.size() == 0) {
			writeHeader(channel, 0);
			channel.force(true);
		}
	}

	private static void writeHeader(FileChannel ch, long position) throws IOException {
		ByteBuffer header = ByteBuffer.allocate(12);
		header.putInt(HEADER_MAGIC);
		header.putInt(HEADER_VERSION);
		header.putInt(0); // reserved
		header.flip();
		ch.position(position);
		while (header.hasRemaining()) ch.write(header);
	}

	private void rebuildIndex() throws IOException {
		index.clear();
		channel.position(0);
		ByteBuffer header = ByteBuffer.allocate(12);
		int read = channel.read(header);
		if (read < 12) return;
		header.flip();
		int magic = header.getInt();
		if (magic != HEADER_MAGIC) throw new IOException("Invalid log magic");
		header.getInt(); // version
		header.getInt(); // reserved
		long pos = 12;
		ByteBuffer lenBuf = ByteBuffer.allocate(9); // type(1) + key(4) + val(4)
		while (true) {
			lenBuf.clear();
			int n = channel.read(lenBuf, pos);
			if (n < 9) break;
			lenBuf.flip();
			byte type = lenBuf.get();
			int keyLen = lenBuf.getInt();
			int valLen = lenBuf.getInt();
			long entryStart = pos;
			long totalLen = 9L + keyLen + (Math.max(valLen, 0));
			ByteBuffer keyBuf = ByteBuffer.allocate(keyLen);
			readFully(channel, keyBuf, pos + 9);
			byte[] keyBytes = keyBuf.array();
			ByteArrayKey key = new ByteArrayKey(keyBytes);
			if (type == LogEntry.TYPE_PUT) {
				index.put(key, new ValuePointer(entryStart, (int) totalLen, false));
			} else if (type == LogEntry.TYPE_DELETE) {
				index.put(key, new ValuePointer(entryStart, (int) totalLen, true));
			} else {
				break; // unknown type → stop
			}
			pos += totalLen;
		}
	}

	private static void readFully(FileChannel ch, ByteBuffer buf, long position) throws IOException {
		long off = position;
		while (buf.hasRemaining()) {
			int r = ch.read(buf, off);
			if (r == -1) throw new IOException("Unexpected EOF");
			off += r;
		}
	}

	@Override
	public synchronized void put(byte[] key, byte[] value) throws IOException {
		ensureOpen();
		if (key == null || value == null) throw new IllegalArgumentException("key/value cannot be null");
		ByteBuffer header = ByteBuffer.allocate(9);
		header.put(LogEntry.TYPE_PUT);
		header.putInt(key.length);
		header.putInt(value.length);
		header.flip();
		long pos = channel.size();
		channel.position(pos);
		while (header.hasRemaining()) channel.write(header);
		channel.write(ByteBuffer.wrap(key));
		channel.write(ByteBuffer.wrap(value));
		if (forceOnWrite) channel.force(true);
		index.put(new ByteArrayKey(key), new ValuePointer(pos, 9 + key.length + value.length, false));
	}

	@Override
	public synchronized byte[] get(byte[] key) throws IOException {
		ensureOpen();
		ValuePointer vp = index.get(new ByteArrayKey(key));
		if (vp == null || vp.tombstone) return null;
		ByteBuffer lenBuf = ByteBuffer.allocate(9);
		readFully(channel, lenBuf, vp.position);
		lenBuf.flip();
		byte type = lenBuf.get();
		int keyLen = lenBuf.getInt();
		int valLen = lenBuf.getInt();
		if (type != LogEntry.TYPE_PUT) return null;
		long valuePos = vp.position + 9 + keyLen;
		ByteBuffer valBuf = ByteBuffer.allocate(valLen);
		readFully(channel, valBuf, valuePos);
		return valBuf.array();
	}

	@Override
	public synchronized void delete(byte[] key) throws IOException {
		ensureOpen();
		ByteBuffer header = ByteBuffer.allocate(9);
		header.put(LogEntry.TYPE_DELETE);
		header.putInt(key.length);
		header.putInt(0);
		header.flip();
		long pos = channel.size();
		channel.position(pos);
		while (header.hasRemaining()) channel.write(header);
		channel.write(ByteBuffer.wrap(key));
		if (forceOnWrite) channel.force(true);
		index.put(new ByteArrayKey(key), new ValuePointer(pos, 9 + key.length, true));
	}

	@Override
	public synchronized void flush() throws IOException {
		ensureOpen();
		channel.force(true);
	}

	@Override
	public synchronized void compact() throws IOException {
		ensureOpen();
		Path tmp = dataDir.resolve("data.compacting");
		Files.deleteIfExists(tmp);
		try (RandomAccessFile newRaf = new RandomAccessFile(tmp.toFile(), "rw");
		     FileChannel newCh = newRaf.getChannel()) {
			writeHeader(newCh, 0);
			for (Map.Entry<ByteArrayKey, ValuePointer> e : index.entrySet()) {
				ByteArrayKey key = e.getKey();
				ValuePointer vp = e.getValue();
				if (vp.tombstone) continue;
				byte[] value = get(key.data);
				if (value == null) continue;
				ByteBuffer header = ByteBuffer.allocate(9);
				header.put(LogEntry.TYPE_PUT);
				header.putInt(key.data.length);
				header.putInt(value.length);
				header.flip();
				newCh.position(newCh.size());
				while (header.hasRemaining()) newCh.write(header);
				newCh.write(ByteBuffer.wrap(key.data));
				newCh.write(ByteBuffer.wrap(value));
			}
			newCh.force(true);
		}
		channel.close();
		raf.close();
		Files.move(tmp, logPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		openOrCreate();
		rebuildIndex();
	}

	private void ensureOpen() throws IOException {
		if (closed) throw new IOException("Store is closed");
	}

	@Override
	public synchronized void close() throws IOException {
		if (closed) return;
		channel.force(true);
		channel.close();
		raf.close();
		closed = true;
	}

	@Override
	public void destroy() throws Exception {
		close();
	}
} 