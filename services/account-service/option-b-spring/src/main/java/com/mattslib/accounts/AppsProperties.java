package com.mattslib.accounts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Everything that differs between apps lives here, read from {@code accounts.*} in
 * application.yml. Adding a new app is a config change, not a code change.
 */
@ConfigurationProperties(prefix = "accounts")
public class AppsProperties {

    /** Public URL of this service; it goes into every token as "iss". */
    private String issuer = "http://localhost:8190";

    /** Folder for the signing key and the database. */
    private String dataDir = "./data";

    /** Registered apps, keyed by their OAuth client id. */
    private Map<String, App> apps = new LinkedHashMap<>();

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public String getDataDir() { return dataDir; }
    public void setDataDir(String dataDir) { this.dataDir = dataDir; }
    public Map<String, App> getApps() { return apps; }
    public void setApps(Map<String, App> apps) { this.apps = apps; }

    public App app(String clientId) {
        return clientId == null ? null : apps.get(clientId);
    }

    public static class App {
        private String name;
        private List<String> redirectUris = new ArrayList<>();
        private List<String> postLogoutRedirectUris = new ArrayList<>();
        private List<Field> fields = new ArrayList<>();

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public List<String> getRedirectUris() { return redirectUris; }
        public void setRedirectUris(List<String> redirectUris) { this.redirectUris = redirectUris; }
        public List<String> getPostLogoutRedirectUris() { return postLogoutRedirectUris; }
        public void setPostLogoutRedirectUris(List<String> uris) { this.postLogoutRedirectUris = uris; }
        public List<Field> getFields() { return fields; }
        public void setFields(List<Field> fields) { this.fields = fields; }
    }

    /** One extra profile field an app wants, e.g. phone or organisation. */
    public static class Field {
        private String key;
        private String label;
        /** text, email, tel or select. */
        private String type = "text";
        private boolean required;
        private List<String> options = new ArrayList<>();

        public String getKey() { return key; }
        public void setKey(String key) { this.key = key; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public boolean isRequired() { return required; }
        public void setRequired(boolean required) { this.required = required; }
        public List<String> getOptions() { return options; }
        public void setOptions(List<String> options) { this.options = options; }
    }
}
