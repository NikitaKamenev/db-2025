package ru.kamenev.db.impl;

import org.springframework.beans.factory.DisposableBean;
import ru.kamenev.db.api.KeyValueStore;

import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

public class DiskKeyValueStore implements KeyValueStore, Closeable, DisposableBean {
	private static final int HEADER_MAGIC = 0x6B766C67; // "kvlg"
	private static final int HEADER_VERSION = 1;
	private static final int HEADER_SIZE = 12; // magic(4) + version(4) + reserved(4)

	private final Path dataDir;
	private final Path logPath;
	private RandomAccessFile raf;
	private FileChannel channel;
	private MappedByteBuffer mappedBuffer;
	private final Map<ByteArrayKey, ValuePointer> index = new HashMap<>();
	private volatile boolean closed = false;
	private final boolean forceOnWrite;

	private DiskKeyValueStore(Path dataDir, Path logPath, boolean forceOnWrite) {
		this.dataDir = dataDir;
		this.logPath = logPath;
		this.forceOnWrite = forceOnWrite;
	}

	public static DiskKeyValueStore create(String dataDirectory,
	                                      boolean forceOnEveryWrite) throws IOException {
		Path dataDir = Path.of(dataDirectory);
		Files.createDirectories(dataDir);
		Path logPath = dataDir.resolve("data.log");

		DiskKeyValueStore store = new DiskKeyValueStore(dataDir, logPath, forceOnEveryWrite);
		store.openOrCreate();
		store.rebuildIndex();
		return store;
	}

	private void openOrCreate() throws IOException {
		boolean exists = Files.exists(logPath);
		raf = new RandomAccessFile(logPath.toFile(), "rw");
		channel = raf.getChannel();
		if (!exists || channel.size() == 0) {
			writeHeader(channel, 0);
			channel.force(true);
		}
		remapFile();
	}

	private void remapFile() throws IOException {
		unmapBuffer();
		long fileSize = channel.size();
		if (fileSize > 0) {
			mappedBuffer = channel.map(FileChannel.MapMode.READ_WRITE, 0, fileSize);
		}
	}
	
	private void unmapBuffer() {
		if (mappedBuffer != null) {
			mappedBuffer = null;
			System.gc();
		}
	}
	
	private void replaceFileWithRetry(Path tmp, Path target) throws IOException {
		int maxRetries = 3;
		for (int i = 0; i < maxRetries; i++) {
			try {
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				return;
			} catch (IOException e) {
				if (i == maxRetries - 1) {
					try {
						Files.copy(tmp, target, StandardCopyOption.REPLACE_EXISTING);
						Files.delete(tmp);
						return;
					} catch (IOException copyException) {
						throw e;
					}
				}
				try {
					Thread.sleep(50 * (i + 1));
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					throw new IOException("Interrupted during file replacement", ie);
				}
			}
		}
	}

	private static void writeHeader(FileChannel ch, long position) throws IOException {
		ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
		header.putInt(HEADER_MAGIC);
		header.putInt(HEADER_VERSION);
		header.putInt(0); // reserved
		header.flip();
		ch.position(position);
		while (header.hasRemaining()) {
			ch.write(header);
		}
	}

	private void rebuildIndex() throws IOException {
		index.clear();
		remapFile();
		
		if (mappedBuffer == null || mappedBuffer.capacity() < HEADER_SIZE) {
			return;
		}

		long fileSize = mappedBuffer.capacity();
		if (fileSize > 50 * 1024 * 1024) {
			compact();
			return;
		}
		
		mappedBuffer.position(0);
		if (mappedBuffer.remaining() < HEADER_SIZE) {
			return;
		}
		
		int magic = mappedBuffer.getInt();
		if (magic != HEADER_MAGIC) {
			throw new IOException("Invalid log magic");
		}
		mappedBuffer.getInt(); // version
		mappedBuffer.getInt(); // reserved
		
		long pos = HEADER_SIZE;
		while (pos + 9 <= mappedBuffer.capacity()) {
			mappedBuffer.position((int) pos);
			if (mappedBuffer.remaining() < 9) {
				break;
			}
			
			byte type = mappedBuffer.get();
			int keyLen = mappedBuffer.getInt();
			int valLen = mappedBuffer.getInt();
			long entryStart = pos;
			long totalLen = 9L + keyLen + (Math.max(valLen, 0));
			
			if (pos + totalLen > mappedBuffer.capacity()) {
				break;
			}

			byte[] keyBytes = new byte[keyLen];
			mappedBuffer.get(keyBytes);
			ByteArrayKey key = new ByteArrayKey(keyBytes);
			
			if (type == LogEntry.TYPE_PUT) {
				index.put(key, new ValuePointer(entryStart, (int) totalLen, false));
			} else if (type == LogEntry.TYPE_DELETE) {
				index.put(key, new ValuePointer(entryStart, (int) totalLen, true));
			} else {
				throw new IOException("Unknown type: " + type + " at position " + pos);
			}
			pos += totalLen;
		}
	}

	@Override
	public synchronized void put(byte[] key, byte[] value) throws IOException {
		ensureOpen();
		if (key == null || value == null) {
			throw new IllegalArgumentException("key/value cannot be null");
		}

		ByteBuffer header = ByteBuffer.allocate(9);
		header.put(LogEntry.TYPE_PUT);
		header.putInt(key.length);
		header.putInt(value.length);
		header.flip();
		long pos = channel.size();
		channel.position(pos);
		while (header.hasRemaining()) {
			channel.write(header);
		}
		channel.write(ByteBuffer.wrap(key));
		channel.write(ByteBuffer.wrap(value));
		if (forceOnWrite) {
			channel.force(true);
		}

		remapFile();
		
		index.put(new ByteArrayKey(key), new ValuePointer(pos, 9 + key.length + value.length, false));

		if (index.size() % 1000 == 0 && channel.size() > 10 * 1024 * 1024) {
			compact();
		}
	}

	@Override
	public synchronized byte[] get(byte[] key) throws IOException {
		ensureOpen();
		ValuePointer vp = index.get(new ByteArrayKey(key));
		if (vp == null || vp.tombstone) {
			return null;
		}
		
		if (mappedBuffer == null || vp.position + 9 > mappedBuffer.capacity()) {
			return null;
		}
		
		mappedBuffer.position((int) vp.position);
		if (mappedBuffer.remaining() < 9) {
			return null;
		}
		
		byte type = mappedBuffer.get();
		int keyLen = mappedBuffer.getInt();
		int valLen = mappedBuffer.getInt();
		if (type != LogEntry.TYPE_PUT) {
			return null;
		}
		
		long valuePos = vp.position + 9 + keyLen;
		if (valuePos + valLen > mappedBuffer.capacity()) {
			return null;
		}

		byte[] value = new byte[valLen];
		mappedBuffer.position((int) valuePos);
		mappedBuffer.get(value);
		return value;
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
		while (header.hasRemaining()) {
			channel.write(header);
		}
		channel.write(ByteBuffer.wrap(key));
		if (forceOnWrite) {
			channel.force(true);
		}

		remapFile();
		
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
				if (vp.tombstone) {
					continue;
				}
				byte[] value = get(key.data);
				if (value == null) {
					continue;
				}
				ByteBuffer header = ByteBuffer.allocate(9);
				header.put(LogEntry.TYPE_PUT);
				header.putInt(key.data.length);
				header.putInt(value.length);
				header.flip();
				newCh.position(newCh.size());
				while (header.hasRemaining()) {
					newCh.write(header);
				}
				newCh.write(ByteBuffer.wrap(key.data));
				newCh.write(ByteBuffer.wrap(value));
			}
			newCh.force(true);
		}

		unmapBuffer();

		channel.close();
		raf.close();

		replaceFileWithRetry(tmp, logPath);
		
		openOrCreate();
		rebuildIndex();
	}

	private void ensureOpen() throws IOException {
		if (closed) {
			throw new IOException("Store is closed");
		}
	}

	@Override
	public synchronized void close() throws IOException {
		if (closed) {
			return;
		}
		channel.force(true);

		unmapBuffer();
		
		channel.close();
		raf.close();
		closed = true;
	}

	@Override
	public void destroy() throws Exception {
		close();
	}

	private static final class ByteArrayKey {
		private final byte[] data;
		private final int hashCode;

		ByteArrayKey(byte[] data) {
			this.data = data.clone();
			this.hashCode = java.util.Arrays.hashCode(data);
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!(obj instanceof ByteArrayKey)) {
				return false;
			}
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

}