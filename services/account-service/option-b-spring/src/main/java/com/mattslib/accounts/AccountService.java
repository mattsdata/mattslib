package com.mattslib.accounts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-up, per-app profile values and the checks on them. */
@Service
public class AccountService {

    private static final Pattern USERNAME = Pattern.compile("[a-zA-Z0-9._-]{3,40}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ()-]{6,20}");
    private static final int MIN_PASSWORD = 10;
    private static final int MAX_VALUE = 200;

    private final AccountRepository accounts;
    private final ProfileValueRepository values;
    private final PasswordEncoder encoder;
    private final AppsProperties apps;

    public AccountService(AccountRepository accounts, ProfileValueRepository values,
                          PasswordEncoder encoder, AppsProperties apps) {
        this.accounts = accounts;
        this.values = values;
        this.encoder = encoder;
        this.apps = apps;
    }

    /** Thrown with a list of messages the form can show next to the fields. */
    public static class ValidationException extends RuntimeException {
        private final Map<String, String> errors;

        public ValidationException(Map<String, String> errors) {
            super(String.join("; ", errors.values()));
            this.errors = errors;
        }

        public Map<String, String> getErrors() { return errors; }
    }

    @Transactional
    public Account register(String username, String email, String password, String appId,
                            Map<String, String> appValues) {
        Map<String, String> errors = new LinkedHashMap<>();
        username = username == null ? "" : username.trim();
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches()) {
            errors.put("username", "3 to 40 letters, numbers, dots, dashes or underscores.");
        } else if (accounts.existsByUsernameIgnoreCase(username)) {
            errors.put("username", "That username is taken.");
        }
        if (!EMAIL.matcher(email).matches()) {
            errors.put("email", "Enter a valid email address.");
        } else if (accounts.existsByEmailIgnoreCase(email)) {
            errors.put("email", "An account with this email already exists.");
        }
        if (password == null || password.length() < MIN_PASSWORD) {
            errors.put("password", "Use at least " + MIN_PASSWORD + " characters.");
        }
        errors.putAll(checkAppValues(appId, appValues));
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        Account account = accounts.save(new Account(username, email, encoder.encode(password)));
        storeAppValues(account.getId(), appId, appValues);
        return account;
    }

    /** Saves the extra fields one app asked for, after checking them. */
    @Transactional
    public void saveAppValues(UUID accountId, String appId, Map<String, String> appValues) {
        Map<String, String> errors = checkAppValues(appId, appValues);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        storeAppValues(accountId, appId, appValues);
    }

    /** Values this user has given for one app, keyed by field. */
    public Map<String, String> appValues(UUID accountId, String appId) {
        Map<String, String> out = new LinkedHashMap<>();
        for (ProfileValue v : values.findByAccountIdAndAppId(accountId, appId)) {
            out.put(v.getFieldKey(), v.getValue());
        }
        return out;
    }

    /** Required fields of this app that the user has not filled yet. */
    public List<AppsProperties.Field> missingRequired(UUID accountId, String appId) {
        AppsProperties.App app = apps.app(appId);
        if (app == null) {
            return List.of();
        }
        Map<String, String> have = appValues(accountId, appId);
        List<AppsProperties.Field> missing = new ArrayList<>();
        for (AppsProperties.Field f : app.getFields()) {
            if (f.isRequired() && isBlank(have.get(f.getKey()))) {
                missing.add(f);
            }
        }
        return missing;
    }

    public Account byUsername(String username) {
        return accounts.findByUsernameIgnoreCase(username).orElseThrow();
    }

    private Map<String, String> checkAppValues(String appId, Map<String, String> given) {
        Map<String, String> errors = new LinkedHashMap<>();
        AppsProperties.App app = apps.app(appId);
        if (app == null) {
            return errors;
        }
        for (AppsProperties.Field f : app.getFields()) {
            String v = given == null ? null : given.get(f.getKey());
            v = v == null ? "" : v.trim();
            if (v.isEmpty()) {
                if (f.isRequired()) {
                    errors.put(f.getKey(), f.getLabel() + " is required.");
                }
                continue;
            }
            if (v.length() > MAX_VALUE) {
                errors.put(f.getKey(), f.getLabel() + " is too long.");
            } else if ("email".equals(f.getType()) && !EMAIL.matcher(v).matches()) {
                errors.put(f.getKey(), "Enter a valid email address.");
            } else if ("tel".equals(f.getType()) && !PHONE.matcher(v).matches()) {
                errors.put(f.getKey(), "Enter a valid phone number.");
            } else if ("select".equals(f.getType()) && !f.getOptions().contains(v)) {
                errors.put(f.getKey(), "Pick one of the options.");
            }
        }
        return errors;
    }

    private void storeAppValues(UUID accountId, String appId, Map<String, String> given) {
        AppsProperties.App app = apps.app(appId);
        if (app == null || given == null) {
            return;
        }
        // Only keys the app declared are stored, so a form can't smuggle in extra data.
        for (AppsProperties.Field f : app.getFields()) {
            String v = given.get(f.getKey());
            if (isBlank(v)) {
                continue;
            }
            String clean = v.trim();
            ProfileValue row = values.findByAccountIdAndAppIdAndFieldKey(accountId, appId, f.getKey())
                    .orElseGet(() -> new ProfileValue(accountId, appId, f.getKey(), clean));
            row.setValue(clean);
            values.save(row);
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
