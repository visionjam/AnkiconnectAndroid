package com.kamwithk.ankiconnectandroid.request_parsers;

/**
 * One card template from AnkiConnect's {@code updateModelTemplates} action.
 *
 * <p>AnkiConnect sends {@code {"Front": "...", "Back": "..."}} keyed by the template name (for
 * example {@code "Card 1"}). Field names match the JSON keys so Gson can deserialize them
 * directly.
 */
public class TemplateRequest {
    private final String Front;
    private final String Back;

    public TemplateRequest(String front, String back) {
        this.Front = front;
        this.Back = back;
    }

    public String getFront() {
        return Front;
    }

    public String getBack() {
        return Back;
    }
}
