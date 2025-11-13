package ru.kamenev.db.audit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.audit")
public class AuditProperties {
    public enum Mode { AUTH_ONLY, ALL_REQUESTS }

    private boolean enabled = true;
    private Mode mode = Mode.AUTH_ONLY;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode;
    }
}


