package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;
import jakarta.persistence.*;

import java.time.LocalDateTime;

    @Entity
    @Table(name = "app_setting")
public class AppSetting {
        @Id
        @Column(name = "setting_key", length = 60)
        private String settingKey;

        @Column(name = "setting_value", nullable = false, length = 100)
        private String settingValue;

        @Column(name = "description", nullable = false, length = 255)
        private String description;

        @Column(name = "updated_by")
        private UUID updatedBy;

        @Column(name = "updated_at", insertable = false, updatable = false)
        private LocalDateTime updatedAt;

        protected AppSetting() { }

        public String getSettingKey() { return settingKey; }
        public String getSettingValue() { return settingValue; }
        public String getDescription() { return description; }
        public UUID getUpdatedBy() { return updatedBy; }
        public LocalDateTime getUpdatedAt() { return updatedAt; }

        public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
        public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }
    }
