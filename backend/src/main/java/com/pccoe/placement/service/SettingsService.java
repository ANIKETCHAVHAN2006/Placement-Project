package com.pccoe.placement.service;

import com.pccoe.placement.model.AppSetting;
import com.pccoe.placement.repo.AppSettingRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SettingsService {
    public static final String COLLEGE_NAME = "collegeName";
    public static final String COLLEGE_SHORT = "collegeShortName";
    public static final String COLLEGE_LOGO = "collegeLogoUrl";
    public static final String POSTER_EXTRA_FIELDS = "posterExtraFields"; // comma list admin may enable: role,photo,batch

    private final AppSettingRepository repo;

    public SettingsService(AppSettingRepository repo) {
        this.repo = repo;
    }

    public String get(String key, String fallback) {
        return repo.findById(key).map(AppSetting::getSettingValue).orElse(fallback);
    }

    public void set(String key, String value) {
        repo.save(new AppSetting(key, value));
    }

    public Map<String, String> publicSettings() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(COLLEGE_NAME, get(COLLEGE_NAME, "Pimpri Chinchwad College of Engineering"));
        m.put(COLLEGE_SHORT, get(COLLEGE_SHORT, "PCCOE"));
        m.put(COLLEGE_LOGO, get(COLLEGE_LOGO, ""));
        m.put(POSTER_EXTRA_FIELDS, get(POSTER_EXTRA_FIELDS, ""));
        return m;
    }
}
