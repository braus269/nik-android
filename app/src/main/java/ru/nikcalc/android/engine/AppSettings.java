package ru.nikcalc.android.engine;

import java.util.ArrayList;
import java.util.List;

/** Application settings mirrored from the original NIK options. */
public class AppSettings {
    public AngleMode angleMode = AngleMode.DEG;
    public int accuracy = 12;
    public boolean fixedPoint = false;
    public boolean showKeypad = true;
    public int memoryLimit = 255;

    public String waterDensity = "970";
    public String waterHeat = "4.18";
    public String airHeat = "1.005";
    public String airVolHeat = "1.25";
    public String materialDensity = "7900";
    public String noiseCharacteristic = "-26.2 -16.1 -8.6 -3.2 0 1.2 1 -1.1";

    /** pi, g, e and user constants. Values are expressions or decimal numbers. */
    public List<NamedValue> constants = new ArrayList<>();

    public AppSettings() {
        resetConstants();
    }

    public void resetConstants() {
        constants = new ArrayList<>();
        constants.add(new NamedValue("pi", "3.14159265359"));
        constants.add(new NamedValue("g", "9.80665"));
        constants.add(new NamedValue("e", "2.718281828459"));
    }

    public void resetDefaults() {
        angleMode = AngleMode.DEG;
        accuracy = 12;
        fixedPoint = false;
        showKeypad = true;
        memoryLimit = 255;
        waterDensity = "970";
        waterHeat = "4.18";
        airHeat = "1.005";
        airVolHeat = "1.25";
        materialDensity = "7900";
        noiseCharacteristic = "-26.2 -16.1 -8.6 -3.2 0 1.2 1 -1.1";
        resetConstants();
    }
}
