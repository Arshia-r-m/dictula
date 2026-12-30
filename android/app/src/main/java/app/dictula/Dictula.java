package app.dictula;

import android.app.Application;

public final class Dictula extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Core.start(this);
        Ui.start(this);
    }
}
