package dev.jetta.telemetry;

/** Main-thread subscription. An adapter must deliver fresh observations in the specified
 * units. stop() releases its subscription; cached readings must never be replayed. */
interface VehicleFeed {
    enum Metric {
        RPM("RPM",12000), VOLTAGE("Vehicle 12 V",24);
        final String label;
        final double maximum;
        Metric(String label,double maximum) { this.label=label; this.maximum=maximum; }
        boolean valid(double value) { return Double.isFinite(value) && value>=0 && value<=maximum; }
    }
    interface Listener { void observed(Metric metric,double value); }
    boolean supports(Metric metric);
    void start(Listener listener);
    void stop();
    VehicleFeed UNAVAILABLE = new VehicleFeed() {
        public boolean supports(Metric m) { return false; }
        public void start(Listener l) {}
        public void stop() {}
    };
}
