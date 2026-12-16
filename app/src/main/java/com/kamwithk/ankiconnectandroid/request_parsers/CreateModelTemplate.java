package com.kamwithk.ankiconnectandroid.request_parsers;

/** One card template from AnkiConnect's {@code createModel} action. */
public class CreateModelTemplate {
    private final String name;
    private final String front;
    private final String back;

    public CreateModelTemplate(String name, String front, String back) {
        this.name = name;
        this.front = front;
        this.back = back;
    }

    public String getName() {
        return name;
    }

    public String getFront() {
        return front;
    }

    public String getBack() {
        return back;
    }
}
