package com.dt124.cli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiny dependency-free option parser: supports --key value, --key=value and boolean flags.
 */
public final class CliArgs {

    private final Map<String, List<String>> options = new LinkedHashMap<>();
    private final List<String> positionals = new ArrayList<>();

    public CliArgs(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--")) {
                String key;
                String value;
                int equals = arg.indexOf('=');
                if (equals > 0) {
                    key = arg.substring(2, equals);
                    value = arg.substring(equals + 1);
                } else {
                    key = arg.substring(2);
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        value = args[++i];
                    } else {
                        value = "true";
                    }
                }
                options.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
            } else {
                positionals.add(arg);
            }
        }
    }

    public boolean has(String key) {
        return options.containsKey(key);
    }

    public String get(String key, String defaultValue) {
        List<String> values = options.get(key);
        return values == null || values.isEmpty() ? defaultValue : values.get(values.size() - 1);
    }

    public int getInt(String key, int defaultValue) {
        String value = get(key, null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public double getDouble(String key, double defaultValue) {
        String value = get(key, null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public List<String> getList(String key) {
        return options.getOrDefault(key, List.of());
    }

    public List<String> getPositionals() {
        return positionals;
    }
}
