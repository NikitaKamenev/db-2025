package ru.kamenev.db.access;

import org.junit.jupiter.api.Test;
import ru.kamenev.db.meta.MetaStoreService;
import ru.kamenev.db.registry.DatabaseRegistry;

import static org.assertj.core.api.Assertions.assertThat;

public class DbAccessServiceTest {
    @Test
    void grantAndCheckMaskWorks() throws Exception {
        MetaStoreService meta = new MetaStoreService(new DatabaseRegistry("./target/test-dbs", false), new com.fasterxml.jackson.databind.ObjectMapper());
        DbAccessService svc = new DbAccessService(meta);
        svc.grant("u","db", DbAccessService.PERM_READ | DbAccessService.PERM_WRITE);
        assertThat(svc.has("u","db", DbAccessService.PERM_READ)).isTrue();
        assertThat(svc.has("u","db", DbAccessService.PERM_DELETE)).isFalse();
        svc.revoke("u","db");
        assertThat(svc.has("u","db", DbAccessService.PERM_READ)).isFalse();
    }
}


