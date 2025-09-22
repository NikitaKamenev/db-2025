package ru.kamenev.db.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AuditService {
    private static final Logger LOG = LoggerFactory.getLogger("AUDIT");

    public void authEvent(String username, boolean success, String ip, String userAgent) {
        LOG.info("time={} type=AUTH user={} success={} ip={} ua={}", Instant.now(), username, success, ip, userAgent);
    }

    public void requestEvent(String method, String path, int status, String user, String ip) {
        LOG.info("time={} type=REQUEST user={} method={} path={} status={} ip={}", Instant.now(), user, method, path, status, ip);
    }
}


