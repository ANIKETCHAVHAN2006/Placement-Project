package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

/** Simple key/value settings (college name, college logo URL, poster options...). */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "app_settings")
public class AppSetting {
    @Id
    private String settingKey;
    @Column(length = org.hibernate.Length.LONG)
    private String settingValue;

    public AppSetting() {}

    public AppSetting(String key, String value) {
        this.settingKey = key;
        this.settingValue = value;
    }

    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
}
