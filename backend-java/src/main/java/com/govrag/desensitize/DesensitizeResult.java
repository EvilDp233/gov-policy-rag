package com.govrag.desensitize;

import java.util.List;

public class DesensitizeResult {
    private final String maskedText;
    private final boolean desensitized;
    private final List<String> types;

    public DesensitizeResult(String maskedText, boolean desensitized, List<String> types) {
        this.maskedText = maskedText;
        this.desensitized = desensitized;
        this.types = types;
    }

    public String getMaskedText() {
        return maskedText;
    }

    public boolean isDesensitized() {
        return desensitized;
    }

    public List<String> getTypes() {
        return types;
    }
}
