package dev.litematica.autobuilder.builder;

/** Trạng thái chi tiết của bộ đặt block (hiển thị trong GUI). */
public enum PlacementStatus {
    IDLE("idle"),
    SCANNING("scanning"),
    WORKING("working"),
    WAIT_CONFIRM("wait_confirm"),
    WAIT_RETRY("wait_retry"),
    OUT_OF_REACH("out_of_reach"),
    MISSING_ITEMS("missing_items"),
    WAIT_INVENTORY("wait_inventory"),
    PROTECTED_AREA("protected_area"),
    CANNOT_BUILD("cannot_build"),
    GUI_OPEN("gui_open"),
    PAUSED_BY_SERVER("paused_by_server"),
    DONE("done");

    private final String key;

    PlacementStatus(String key) {
        this.key = key;
    }

    public String translationKey() {
        return "placement." + key;
    }
}
