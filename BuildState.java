package dev.litematica.autobuilder.builder;

public enum BuildState {
    IDLE("idle"),
    RUNNING("running"),
    PAUSED("paused"),
    COMPLETED("completed"),
    ERROR("error");

    private final String key;

    BuildState(String key) {
        this.key = key;
    }

    public String translationKey() {
        return "state." + key;
    }
}
