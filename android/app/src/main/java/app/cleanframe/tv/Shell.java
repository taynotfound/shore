package app.cleanframe.tv;

/** Intent extras and process-wide flags shared by HomeActivity, the services and DeviceBridge. */
final class Shell {
    static final String EXTRA_SAVER = "app.cleanframe.tv.SAVER", EXTRA_HOME_KEY = "app.cleanframe.tv.HOME_KEY";
    /** Origin of the former web interface: its localStorage holds settings HomeActivity migrates once. */
    static final String ORIGIN = "https://appassets.androidplatform.net";
    /** Shore is on screen: the phone keyboard types into Shore's Search instead of another app's field. */
    static volatile boolean front;

    private Shell() { }
}
