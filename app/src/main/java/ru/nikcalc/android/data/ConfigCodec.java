package ru.nikcalc.android.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.AngleMode;
import ru.nikcalc.android.engine.NamedValue;

/** Reader/writer for the original .ini configuration and .sl expression-list formats. */
public final class ConfigCodec {
    private ConfigCodec() {}

    public static class Parsed {
        public AppSettings settings = new AppSettings();
        public List<MemoryItem> memory = new ArrayList<>();
        public List<ListRow> rows = new ArrayList<>();
    }

    private static LinkedHashMap<String, LinkedHashMap<String, String>> sections(String text) {
        LinkedHashMap<String, LinkedHashMap<String, String>> out = new LinkedHashMap<>();
        LinkedHashMap<String, String> cur = null;
        if (text == null) return out;
        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) {
                String name = line.substring(1, line.length() - 1).trim();
                cur = out.get(name);
                if (cur == null) { cur = new LinkedHashMap<>(); out.put(name, cur); }
            } else if (cur != null) {
                int eq = rawLine.indexOf('=');
                if (eq > 0) {
                    String key = rawLine.substring(0, eq).trim();
                    String value = rawLine.substring(eq + 1);
                    cur.put(key, value);
                }
            }
        }
        return out;
    }

    public static Parsed parseIni(String text) {
        Parsed out = new Parsed();
        LinkedHashMap<String, LinkedHashMap<String, String>> sec = sections(text);
        LinkedHashMap<String, String> general = sec.get("General");
        if (general != null) {
            try {
                if (general.containsKey("Accuracy")) {
                    int v = Integer.parseInt(general.get("Accuracy").trim());
                    if (v >= 1 && v <= 16) out.settings.accuracy = v;
                }
            } catch (Exception ignored) {}
            out.settings.fixedPoint = truthy(general.get("OnlyFixPoint"));
            if (general.containsKey("ShowMicroCalc")) out.settings.showKeypad = truthy(general.get("ShowMicroCalc"));
            try {
                if (general.containsKey("MaxCountStrings")) {
                    int v = Integer.parseInt(general.get("MaxCountStrings").trim());
                    if (v >= 10 && v <= 5000) out.settings.memoryLimit = v;
                }
            } catch (Exception ignored) {}
            String angle = general.get("AngleMode");
            if (angle != null && !angle.trim().isEmpty()) {
                out.settings.angleMode = AngleMode.fromKey(angle.trim());
            } else if (truthy(general.get("Grad")) || truthy(general.get("Gradus"))) {
                out.settings.angleMode = AngleMode.GRAD;
            } else if (general.containsKey("Radian")) {
                out.settings.angleMode = truthy(general.get("Radian")) ? AngleMode.DEG : AngleMode.RAD;
            }
        }
        LinkedHashMap<String, String> constants = sec.get("Const");
        if (constants != null) {
            for (Map.Entry<String, String> e : constants.entrySet()) {
                String k = e.getKey();
                String v = e.getValue().trim();
                if (v.isEmpty()) continue;
                switch (k) {
                    case "Ro-Voda": out.settings.waterDensity = v; break;
                    case "Cm-Voda": out.settings.waterHeat = v; break;
                    case "Cm-Vozd": out.settings.airHeat = v; break;
                    case "Cv-Vozd": out.settings.airVolHeat = v; break;
                    case "RoMatTrub": out.settings.materialDensity = v; break;
                    case "HaraktShumomer": out.settings.noiseCharacteristic = v; break;
                    default: break;
                }
            }
        }
        LinkedHashMap<String, String> system = sec.get("SystemConstants");
        if (system != null) {
            for (Map.Entry<String, String> e : system.entrySet()) {
                for (NamedValue nv : out.settings.constants) {
                    if (nv.name.equalsIgnoreCase(e.getKey())) nv.value = e.getValue().trim();
                }
            }
        }
        LinkedHashMap<String, String> user = sec.get("UserConstants");
        if (user != null) {
            for (Map.Entry<String, String> e : user.entrySet()) {
                if (!e.getKey().startsWith("con-")) continue;
                String v = e.getValue();
                int slash = v.indexOf('/');
                if (slash <= 0) continue;
                String name = v.substring(0, slash).trim();
                String value = v.substring(slash + 1).trim();
                if (name.isEmpty()) continue;
                boolean exists = false;
                for (NamedValue nv : out.settings.constants) if (nv.name.equalsIgnoreCase(name)) { nv.value = value; exists = true; break; }
                if (!exists) out.settings.constants.add(new NamedValue(name, value));
            }
        }
        out.memory = parseMemory(sec.get("UserStrings"));
        out.rows = parseListSection(sec.get("Strings"));
        if (out.rows.isEmpty() && out.memory.isEmpty()) {
            // A few older files use [Strings] for the memory list.
            out.memory = parseMemory(sec.get("Strings"));
        }
        return out;
    }

    private static boolean truthy(String v) {
        if (v == null) return false;
        v = v.trim();
        return v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes");
    }

    private static List<MemoryItem> parseMemory(LinkedHashMap<String, String> sec) {
        List<MemoryItem> out = new ArrayList<>();
        if (sec == null) return out;
        for (Map.Entry<String, String> e : sec.entrySet()) {
            if (!e.getKey().startsWith("str-")) continue;
            String[] f = e.getValue().split("//!", -1);
            if (f.length < 2) continue;
            MemoryItem m = new MemoryItem();
            m.expression = f[0];
            m.result = f[1];
            if (f.length >= 4) m.note = f[3];
            else if (f.length == 3) m.note = f[2];
            out.add(m);
        }
        return out;
    }

    private static List<ListRow> parseListSection(LinkedHashMap<String, String> sec) {
        List<ListRow> out = new ArrayList<>();
        if (sec == null) return out;
        for (Map.Entry<String, String> e : sec.entrySet()) {
            if (!e.getKey().startsWith("str-")) continue;
            String[] f = e.getValue().split("//!", -1);
            if (f.length < 2) continue;
            ListRow r = new ListRow();
            r.expression = f[0];
            r.result = f[1];
            if (f.length >= 4) {
                r.enabled = !f[2].trim().equals("#");
                r.note = f[3];
            } else if (f.length == 3) {
                r.note = f[2];
            }
            out.add(r);
        }
        return out;
    }

    public static List<ListRow> parseSl(String text) {
        LinkedHashMap<String, LinkedHashMap<String, String>> sec = sections(text);
        List<ListRow> rows = parseListSection(sec.get("Strings"));
        if (rows.isEmpty()) {
            for (String line : text.split("\\r?\\n")) {
                String l = line.trim();
                if (l.isEmpty() || l.startsWith("[")) continue;
                int eq = l.indexOf('=');
                if (eq > 0 && l.startsWith("str-")) continue;
                rows.add(new ListRow(l, "", "", true));
            }
        }
        return rows;
    }

    private static String cleanup(String s) {
        if (s == null) return "";
        return s.replace("\r", " ").replace("\n", " ").replace("//!", "// !");
    }

    public static String toIni(AppSettings s, List<MemoryItem> memory) {
        StringBuilder sb = new StringBuilder();
        sb.append("[Program]\nName=NIK (ver 1.7.0.24)\n\n");
        sb.append("[General]\n");
        sb.append("CurrentType=0\n");
        sb.append("AngleMode=").append(s.angleMode.key).append('\n');
        sb.append("Radian=").append(s.angleMode == AngleMode.DEG ? "1" : "0").append('\n');
        if (s.angleMode == AngleMode.GRAD) sb.append("Grad=1\n");
        sb.append("Accuracy=").append(s.accuracy).append('\n');
        sb.append("OnlyFixPoint=").append(s.fixedPoint ? "1" : "0").append('\n');
        sb.append("ShowMicroCalc=").append(s.showKeypad ? "1" : "0").append('\n');
        sb.append("MaxCountStrings=").append(s.memoryLimit).append('\n');
        sb.append("StayOnTop=0\nEscExit=0\nAskExit=0\nPrivStr=0\nShowMode=1\n\n");
        sb.append("[SystemConstants]\n");
        for (NamedValue c : s.constants) {
            if (c.name.equalsIgnoreCase("pi") || c.name.equalsIgnoreCase("g") || c.name.equalsIgnoreCase("e")) {
                sb.append(c.name).append('=').append(cleanup(c.value)).append('\n');
            }
        }
        sb.append("\n[Const]\n");
        sb.append("Ro-Voda=").append(cleanup(s.waterDensity)).append('\n');
        sb.append("Cm-Voda=").append(cleanup(s.waterHeat)).append('\n');
        sb.append("Cm-Vozd=").append(cleanup(s.airHeat)).append('\n');
        sb.append("Cv-Vozd=").append(cleanup(s.airVolHeat)).append('\n');
        sb.append("RoMatTrub=").append(cleanup(s.materialDensity)).append('\n');
        sb.append("HaraktShumomer=").append(cleanup(s.noiseCharacteristic)).append("\n\n");
        List<NamedValue> user = new ArrayList<>();
        for (NamedValue c : s.constants) {
            if (!(c.name.equalsIgnoreCase("pi") || c.name.equalsIgnoreCase("g") || c.name.equalsIgnoreCase("e"))) user.add(c);
        }
        sb.append("[UserConstants]\n");
        sb.append("CountConstants=").append(user.size()).append('\n');
        for (int i = 0; i < user.size(); i++) {
            sb.append("con-").append(i + 1).append('=').append(cleanup(user.get(i).name)).append('/').append(cleanup(user.get(i).value)).append('\n');
        }
        sb.append("\n[UserStrings]\n");
        sb.append("CountStrings=").append(memory.size()).append('\n');
        for (int i = 0; i < memory.size(); i++) {
            MemoryItem m = memory.get(i);
            sb.append("str-").append(i + 1).append('=').append(cleanup(m.expression)).append("//!").append(cleanup(m.result)).append("//!").append(cleanup(m.note)).append('\n');
        }
        return sb.toString();
    }

    public static String toSl(List<ListRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("[Program]\nName=NIK (ver 1.7.0.24)\n\n");
        sb.append("[Design]\nColWidths=40 350 150 40 250\n\n");
        sb.append("[Strings]\nCountStrings=").append(rows.size()).append('\n');
        for (int i = 0; i < rows.size(); i++) {
            ListRow r = rows.get(i);
            sb.append("str-").append(i + 1).append('=').append(cleanup(r.expression)).append("//!")
              .append(cleanup(r.result)).append("//!").append(r.enabled ? "" : "#").append("//!").append(cleanup(r.note)).append('\n');
        }
        return sb.toString();
    }

    public static String toTable(List<ListRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("№\tВыражение\tРезультат\tПримечание\n");
        for (int i = 0; i < rows.size(); i++) {
            ListRow r = rows.get(i);
            sb.append(i + 1).append('\t').append(cleanup(r.expression)).append('\t')
              .append(cleanup(r.result)).append('\t').append(cleanup(r.note)).append('\n');
        }
        return sb.toString();
    }
}
