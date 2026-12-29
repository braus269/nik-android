package ru.nikcalc.android.engine;

import java.util.ArrayList;
import java.util.List;

public class Formula {
    public int code;
    public String title;
    public String path;
    public String formula;
    public String resultLabel;
    public String picture;
    public String section;
    public String helpTitle;
    public String specialNote;
    public int inputCount;
    public boolean special;
    public boolean leaf;
    public final List<String> inputs = new ArrayList<>();
    public final List<Integer> children = new ArrayList<>();
}
