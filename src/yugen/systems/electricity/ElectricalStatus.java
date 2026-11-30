package yugen.systems.electricity;

public enum ElectricalStatus{
    operational("Operational"),
    insufficientPower("Insufficient power"),
    undervoltage("Undervoltage"),
    overvoltage("Overvoltage"),
    disconnected("Disconnected"),
    disabled("Disabled");

    public final String label;

    ElectricalStatus(String label){
        this.label = label;
    }
}
