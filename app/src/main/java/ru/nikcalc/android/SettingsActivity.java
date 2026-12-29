package ru.nikcalc.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ru.nikcalc.android.data.ConfigCodec;
import ru.nikcalc.android.data.FileTextUtil;
import ru.nikcalc.android.data.FunctionCatalog;
import ru.nikcalc.android.data.HistoryStore;
import ru.nikcalc.android.data.SettingsStore;
import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.AngleMode;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.NamedValue;

public class SettingsActivity extends Activity {
    private static final int REQ_OPEN_INI = 5101;
    private static final int REQ_SAVE_INI = 5102;
    private static final String[] BASE_NAMES = {"pi", "g", "e"};
    private static final String[] DEFAULT_BASE_VALUES = {"3.14159265359", "9.80665", "2.718281828459"};

    private AppSettings settings;
    private RadioGroup rgAngle;
    private RadioButton rbDeg, rbRad, rbGrad;
    private EditText etAccuracy, etMemoryLimit, etWaterDensity, etWaterHeat, etAirHeat, etAirVolHeat, etMaterialDensity, etNoiseCharacteristic;
    private CheckBox cbFixedPoint, cbShowKeypad;
    private LinearLayout constantsContainer;
    private final List<ConstantModel> constantModels = new ArrayList<>();
    private final List<ConstRowView> constRowViews = new ArrayList<>();

    private static class ConstantModel {
        String name;
        String value;
        boolean base;
        ConstantModel(String name, String value, boolean base) { this.name = name; this.value = value; this.base = base; }
    }

    private static class ConstRowView {
        EditText name;
        EditText value;
        Button remove;
        ConstantModel model;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Настройки");
            getActionBar().setSubtitle("Вычисления, константы и файл .ini");
        }
        rgAngle = findViewById(R.id.rgAngle);
        rbDeg = findViewById(R.id.rbDeg); rbRad = findViewById(R.id.rbRad); rbGrad = findViewById(R.id.rbGrad);
        etAccuracy = findViewById(R.id.etAccuracy);
        etMemoryLimit = findViewById(R.id.etMemoryLimit);
        etWaterDensity = findViewById(R.id.etWaterDensity);
        etWaterHeat = findViewById(R.id.etWaterHeat);
        etAirHeat = findViewById(R.id.etAirHeat);
        etAirVolHeat = findViewById(R.id.etAirVolHeat);
        etMaterialDensity = findViewById(R.id.etMaterialDensity);
        etNoiseCharacteristic = findViewById(R.id.etNoiseCharacteristic);
        cbFixedPoint = findViewById(R.id.cbFixedPoint);
        cbShowKeypad = findViewById(R.id.cbShowKeypad);
        constantsContainer = findViewById(R.id.constantsContainer);
        settings = SettingsStore.load(this);
        populateAll(settings);
        findViewById(R.id.btnAddConstant).setOnClickListener(v -> addConstant());
        findViewById(R.id.btnLoadIni).setOnClickListener(v -> openIni());
        findViewById(R.id.btnSaveIni).setOnClickListener(v -> saveIni());
        findViewById(R.id.btnDefaults).setOnClickListener(v -> confirmDefaults());
        findViewById(R.id.btnSaveSettings).setOnClickListener(v -> saveAndFinish());
    }

    private void populateAll(AppSettings s) {
        if (s.angleMode == AngleMode.RAD) rbRad.setChecked(true);
        else if (s.angleMode == AngleMode.GRAD) rbGrad.setChecked(true);
        else rbDeg.setChecked(true);
        etAccuracy.setText(String.valueOf(s.accuracy));
        etMemoryLimit.setText(String.valueOf(s.memoryLimit));
        cbFixedPoint.setChecked(s.fixedPoint);
        cbShowKeypad.setChecked(s.showKeypad);
        etWaterDensity.setText(s.waterDensity);
        etWaterHeat.setText(s.waterHeat);
        etAirHeat.setText(s.airHeat);
        etAirVolHeat.setText(s.airVolHeat);
        etMaterialDensity.setText(s.materialDensity);
        etNoiseCharacteristic.setText(s.noiseCharacteristic);
        settings = s;
        normalizeConstants(s);
        buildConstantViews();
    }

    private void normalizeConstants(AppSettings s) {
        String[] baseValues = DEFAULT_BASE_VALUES.clone();
        boolean[] found = new boolean[3];
        List<ConstantModel> users = new ArrayList<>();
        for (NamedValue nv : s.constants) {
            if (nv == null || nv.name == null || nv.name.trim().isEmpty()) continue;
            String lower = nv.name.trim().toLowerCase(Locale.ROOT);
            int baseIndex = -1;
            for (int i = 0; i < BASE_NAMES.length; i++) if (BASE_NAMES[i].equals(lower)) baseIndex = i;
            if (baseIndex >= 0) {
                if (!found[baseIndex]) { baseValues[baseIndex] = nv.value == null ? "" : nv.value; found[baseIndex] = true; }
            } else {
                users.add(new ConstantModel(nv.name.trim(), nv.value == null ? "" : nv.value, false));
            }
        }
        constantModels.clear();
        for (int i = 0; i < 3; i++) constantModels.add(new ConstantModel(BASE_NAMES[i], baseValues[i], true));
        constantModels.addAll(users);
    }

    private void buildConstantViews() {
        constantsContainer.removeAllViews();
        constRowViews.clear();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView hName = UiUtil.label(this, "Имя", 11, R.color.text_secondary, true);
        hName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView hValue = UiUtil.label(this, "Значение", 11, R.color.text_secondary, true);
        hValue.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
        header.addView(hName);
        header.addView(hValue);
        View hSpace = new View(this);
        header.addView(hSpace, new LinearLayout.LayoutParams(UiUtil.dp(this, 38), 1));
        constantsContainer.addView(header);
        for (ConstantModel model : constantModels) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, UiUtil.dp(this, 4), 0, 0);
            row.setLayoutParams(rlp);
            EditText name = smallEdit("Имя", model.name, true);
            name.setTypeface(Typeface.MONOSPACE);
            name.setEnabled(!model.base);
            if (model.base) name.setTextColor(getColor(R.color.text_secondary));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            name.setLayoutParams(nlp);
            row.addView(name);
            EditText value = smallEdit("Значение", model.value, true);
            value.setTypeface(Typeface.MONOSPACE);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2);
            vlp.setMargins(UiUtil.dp(this, 6), 0, 0, 0);
            value.setLayoutParams(vlp);
            row.addView(value);
            Button remove = null;
            if (!model.base) {
                remove = UiUtil.button(this, "×", R.drawable.bg_button_secondary, R.color.primary, 18, true);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(UiUtil.dp(this, 34), UiUtil.dp(this, 40));
                blp.setMargins(UiUtil.dp(this, 6), 0, 0, 0);
                remove.setLayoutParams(blp);
                final ConstantModel target = model;
                remove.setOnClickListener(v -> deleteConstant(target));
                row.addView(remove);
            } else {
                View space = new View(this);
                row.addView(space, new LinearLayout.LayoutParams(UiUtil.dp(this, 40), 1));
            }
            constantsContainer.addView(row);
            ConstRowView rv = new ConstRowView();
            rv.name = name; rv.value = value; rv.remove = remove; rv.model = model;
            constRowViews.add(rv);
        }
    }

    private EditText smallEdit(String hint, String value, boolean singleLine) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(14);
        e.setSingleLine(singleLine);
        e.setTextColor(getColor(R.color.text_primary));
        e.setHintTextColor(0xFF8A98A4);
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(UiUtil.dp(this, 8), UiUtil.dp(this, 8), UiUtil.dp(this, 8), UiUtil.dp(this, 8));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        return e;
    }

    private void syncConstantViews() {
        for (ConstRowView rv : constRowViews) {
            rv.model.name = rv.name.getText().toString();
            rv.model.value = rv.value.getText().toString();
        }
    }

    private void addConstant() {
        syncConstantViews();
        constantModels.add(new ConstantModel("", "", false));
        buildConstantViews();
        if (!constRowViews.isEmpty()) {
            EditText e = constRowViews.get(constRowViews.size() - 1).name;
            e.requestFocus();
        }
    }

    private void deleteConstant(ConstantModel model) {
        syncConstantViews();
        constantModels.remove(model);
        buildConstantViews();
    }

    private AppSettings readUi() throws EvalException {
        syncConstantViews();
        AppSettings s = new AppSettings();
        if (rbRad.isChecked()) s.angleMode = AngleMode.RAD;
        else if (rbGrad.isChecked()) s.angleMode = AngleMode.GRAD;
        else s.angleMode = AngleMode.DEG;
        try {
            s.accuracy = Integer.parseInt(etAccuracy.getText().toString().trim());
        } catch (NumberFormatException e) {
            throw new EvalException("Точность должна быть целым числом от 1 до 16");
        }
        try {
            s.memoryLimit = Integer.parseInt(etMemoryLimit.getText().toString().trim());
        } catch (NumberFormatException e) {
            throw new EvalException("Размер памяти должен быть целым числом от 10 до 5000");
        }
        s.fixedPoint = cbFixedPoint.isChecked();
        s.showKeypad = cbShowKeypad.isChecked();
        s.waterDensity = etWaterDensity.getText().toString().trim();
        s.waterHeat = etWaterHeat.getText().toString().trim();
        s.airHeat = etAirHeat.getText().toString().trim();
        s.airVolHeat = etAirVolHeat.getText().toString().trim();
        s.materialDensity = etMaterialDensity.getText().toString().trim();
        s.noiseCharacteristic = etNoiseCharacteristic.getText().toString().trim();
        s.constants = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ConstantModel model : constantModels) {
            String name = model.name == null ? "" : model.name.trim();
            String value = model.value == null ? "" : model.value.trim();
            if (name.isEmpty()) throw new EvalException("Имя константы не может быть пустым");
            if (value.isEmpty()) throw new EvalException("Укажите значение константы «" + name + "»");
            if (!model.base) {
                if (!validIdentifier(name)) throw new EvalException("Недопустимое имя константы «" + name + "»: используйте буквы, цифры и _; имя должно начинаться с буквы или _");
                for (String b : BASE_NAMES) if (b.equalsIgnoreCase(name)) throw new EvalException("Имя «" + name + "» занято системной константой");
                for (String fn : FunctionCatalog.FUNCTIONS) if (fn.equalsIgnoreCase(name)) throw new EvalException("Имя «" + name + "» совпадает с именем функции");
            }
            String key = name.toLowerCase(Locale.ROOT);
            if (!names.add(key)) throw new EvalException("Имя константы «" + name + "» указано дважды");
            s.constants.add(new NamedValue(name, value));
        }
        String error = SettingsStore.validate(s);
        if (error != null) throw new EvalException(error);
        return s;
    }

    private boolean validIdentifier(String name) {
        if (name.isEmpty()) return false;
        char first = name.charAt(0);
        if (!(Character.isLetter(first) || first == '_')) return false;
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '_')) return false;
        }
        return true;
    }

    private void saveAndFinish() {
        try {
            AppSettings s = readUi();
            settings = s;
            SettingsStore.save(this, s);
            Toast.makeText(this, "Настройки сохранены", Toast.LENGTH_SHORT).show();
            finish();
        } catch (EvalException e) {
            showError(e.getMessage());
        }
    }

    private void confirmDefaults() {
        new AlertDialog.Builder(this)
                .setTitle("Сбросить настройки?")
                .setMessage("Параметры вычислений, константы и коэффициенты будут возвращены к значениям по умолчанию. Память калькулятора не изменится.")
                .setPositiveButton("Сбросить", (d, w) -> {
                    AppSettings defaults = new AppSettings();
                    populateAll(defaults);
                    Toast.makeText(this, "Значения по умолчанию применены. Нажмите «Сохранить».", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openIni() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_OPEN_INI);
    }

    private void saveIni() {
        try {
            AppSettings s = readUi();
            String text = ConfigCodec.toIni(s, HistoryStore.load(this));
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_TITLE, "nik.ini");
            currentIniText = text;
            startActivityForResult(i, REQ_SAVE_INI);
        } catch (EvalException e) {
            showError(e.getMessage());
        }
    }

    private String currentIniText;

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (requestCode == REQ_SAVE_INI) {
                if (currentIniText == null) return;
                OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                if (out == null) throw new Exception("Не удалось записать файл");
                FileTextUtil.writeText(out, currentIniText, FileTextUtil.windows1251());
                Toast.makeText(this, "Файл настроек сохранён", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_OPEN_INI) {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new Exception("Не удалось открыть файл");
                String text = FileTextUtil.readAll(in);
                String lower = text.toLowerCase(Locale.ROOT);
                if (!lower.contains("[general]") && !lower.contains("[const]") && !lower.contains("[userconstants]") && !lower.contains("[userstrings]")) {
                    showError("Это не файл настроек НИК (.ini)");
                    return;
                }
                ConfigCodec.Parsed parsed = ConfigCodec.parseIni(text);
                String error = SettingsStore.validate(parsed.settings);
                if (error != null) {
                    showError("Файл содержит недопустимые настройки: " + error);
                    return;
                }
                int memoryCount = parsed.memory.size();
                String msg = "Настройки из файла будут применены." + (memoryCount > 0
                        ? "\nПамять калькулятора будет заменена записями из файла (" + memoryCount + " шт.)."
                        : "\nЗаписей памяти в файле нет — текущая память сохранится.");
                new AlertDialog.Builder(this)
                        .setTitle("Загрузить настройки?")
                        .setMessage(msg)
                        .setPositiveButton("Загрузить", (d, w) -> {
                            settings = parsed.settings;
                            SettingsStore.save(this, settings);
                            if (!parsed.memory.isEmpty()) {
                                while (parsed.memory.size() > Math.max(10, settings.memoryLimit)) parsed.memory.remove(0);
                                HistoryStore.save(this, parsed.memory);
                            }
                            populateAll(settings);
                            Toast.makeText(this, "Настройки из файла загружены", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
            }
        } catch (Exception e) {
            showError("Ошибка файла: " + e.getMessage());
        }
    }

    private void showError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Настройки")
                .setMessage(message == null ? "Ошибка" : message)
                .setPositiveButton("Закрыть", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        try {
            AppSettings s = readUi();
            settings = s;
            SettingsStore.save(this, s);
            setResult(RESULT_OK);
            finish();
        } catch (EvalException e) {
            showError(e.getMessage());
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_settings, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) { onBackPressed(); return true; }
        if (id == R.id.menu_settings_save) { saveAndFinish(); return true; }
        if (id == R.id.menu_settings_cancel) { setResult(RESULT_CANCELED); finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
}
