package ru.nikcalc.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ru.nikcalc.android.data.FormulaRepository;
import ru.nikcalc.android.data.HistoryStore;
import ru.nikcalc.android.data.LiteratureRepository;
import ru.nikcalc.android.data.SettingsStore;
import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.BuiltinEngine;
import ru.nikcalc.android.engine.CalcResult;
import ru.nikcalc.android.engine.ConstantsUtil;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.Formula;
import ru.nikcalc.android.engine.NumberFormatUtil;

public class FormulaDetailActivity extends Activity {
    private Formula formula;
    private AppSettings settings;
    private Map<String, BigDecimal> constants;
    private final List<EditText> fields = new ArrayList<>();
    private TextView resultView;
    private TextView resultLabelView;
    private LinearLayout inputs;
    private TextView template;
    private TextView note;
    private Button btnCalculate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_formula_detail);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Расчёт");
        }
        int code = getIntent().getIntExtra("code", 0);
        formula = FormulaRepository.get(this).byCode(code);
        if (formula == null) {
            Toast.makeText(this, "Расчёт не найден", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        settings = SettingsStore.load(this);
        try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
        inputs = findViewById(R.id.detailInputs);
        resultView = findViewById(R.id.detailResult);
        resultLabelView = findViewById(R.id.detailResultLabel);
        template = findViewById(R.id.detailTemplate);
        note = findViewById(R.id.detailNote);
        btnCalculate = findViewById(R.id.btnDetailCalculate);

        ((TextView) findViewById(R.id.detailTitle)).setText(formula.title);
        ((TextView) findViewById(R.id.detailPath)).setText(formula.path);
        ImageView image = findViewById(R.id.detailImage);
        if (formula.picture != null && !formula.picture.isEmpty()) {
            try (InputStream in = getAssets().open("pict/" + formula.picture + ".jpg")) {
                Bitmap bm = BitmapFactory.decodeStream(in);
                image.setImageBitmap(bm);
                image.setVisibility(bm == null ? android.view.View.GONE : android.view.View.VISIBLE);
            } catch (Exception e) {
                image.setVisibility(android.view.View.GONE);
            }
        } else {
            image.setVisibility(android.view.View.GONE);
        }

        buildInputs();
        if (savedInstanceState == null) {
            String fill = getIntent().getStringExtra("fill_expression");
            if (fill != null) fillFieldsFromExpression(fill);
        }
        refreshFormulaText();
        resultLabelView.setText(formula.resultLabel == null ? "" : formula.resultLabel);
        btnCalculate.setOnClickListener(v -> calculate());
        findViewById(R.id.btnDetailLiterature).setOnClickListener(v -> showLiterature());
        findViewById(R.id.btnDetailInsert).setOnClickListener(v -> insertToCalculator(false));
        findViewById(R.id.btnDetailInsertFormula).setOnClickListener(v -> insertToCalculator(true));
    }

    @Override
    protected void onResume() {
        super.onResume();
        settings = SettingsStore.load(this);
        try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
        refreshFormulaText();
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }


    private void fillFieldsFromExpression(String expression) {
        if (expression == null || fields.isEmpty()) return;
        String clean = expression;
        int comment = clean.indexOf("//");
        if (comment >= 0) clean = clean.substring(0, comment);
        List<String> args = new ArrayList<>();
        int i = 0;
        while (true) {
            int start = clean.indexOf('[', i);
            if (start < 0) break;
            int end = clean.indexOf(']', start + 1);
            if (end < 0) break;
            args.add(clean.substring(start + 1, end));
            i = end + 1;
        }
        if (args.isEmpty()) return;
        if (formula.code == 5001 || formula.code == 5002) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < args.size(); k++) {
                if (k > 0) sb.append(' ');
                sb.append(args.get(k).trim());
            }
            fields.get(0).setText(sb.toString());
        } else if (formula.code == 50301) {
            fields.get(0).setText(args.get(0).trim());
            StringBuilder sb = new StringBuilder();
            for (int k = 1; k < args.size(); k++) {
                if (k > 1) sb.append(' ');
                sb.append(args.get(k).trim());
            }
            if (fields.size() > 1) fields.get(1).setText(sb.toString());
        } else {
            for (int k = 0; k < args.size() && k < fields.size(); k++) {
                fields.get(k).setText(args.get(k).trim());
            }
        }
    }

    private void refreshFormulaText() {
        if (formula.special) {
            template.setVisibility(android.view.View.VISIBLE);
            template.setText("Особый расчёт: " + (formula.specialNote == null ? formula.formula : formula.specialNote));
            note.setText(formula.resultLabel == null ? "" : "Результат: " + formula.resultLabel);
        } else {
            String text = BuiltinEngine.substituteSettings(formula, settings);
            template.setVisibility(android.view.View.VISIBLE);
            template.setText("Формула: " + text);
            note.setText(formula.resultLabel == null ? "" : "Результат: " + formula.resultLabel);
        }
    }

    private void buildInputs() {
        inputs.removeAllViews();
        fields.clear();
        int count = Math.max(1, formula.inputCount);
        for (int i = 0; i < count; i++) {
            String labelText;
            if (i < formula.inputs.size()) labelText = formula.inputs.get(i);
            else if (formula.code == 5001 || formula.code == 5002) labelText = "Уровни шума, дБ (через пробел)";
            else labelText = "Исходное значение " + (i + 1);
            TextView label = UiUtil.label(this, labelText, 13, R.color.text_primary, true);
            label.setPadding(0, UiUtil.dp(this, 10), 0, 0);
            inputs.addView(label);
            EditText ed = new EditText(this);
            ed.setBackgroundResource(R.drawable.bg_input);
            ed.setTextSize(16);
            ed.setTextColor(getColor(R.color.text_primary));
            ed.setHintTextColor(0xFF8A98A4);
            ed.setTypeface(Typeface.MONOSPACE);
            ed.setSingleLine(true);
            ed.setImeOptions(EditorInfo.IME_ACTION_DONE);
            ed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            if (formula.code == 50301) ed.setHint("чч:мм:сс или -чч:мм:сс");
            else if (formula.code == 5001 || formula.code == 5002) ed.setHint("40 45 50 55 60 65 70 75");
            else ed.setHint("число или выражение");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, UiUtil.dp(this, 6), 0, UiUtil.dp(this, 4));
            ed.setLayoutParams(lp);
            ed.setPadding(UiUtil.dp(this, 12), UiUtil.dp(this, 12), UiUtil.dp(this, 12), UiUtil.dp(this, 12));
            inputs.addView(ed);
            fields.add(ed);
        }
    }

    private List<String> collectArgs(boolean forCalculation) {
        List<String> args = new ArrayList<>();
        boolean noise = formula.code == 5001 || formula.code == 5002;
        boolean time = formula.code == 50301;
        for (EditText ed : fields) {
            String v = ed.getText().toString().trim();
            if ((noise || time) && v.isEmpty()) continue;
            if (v.isEmpty()) v = "0";
            args.add(v);
        }
        return args;
    }

    private void calculate() {
        List<String> args = collectArgs(true);
        try {
            CalcResult cr = BuiltinEngine.calculate(formula, args, settings, constants);
            String text = cr.number != null ? NumberFormatUtil.format(cr.number, settings) : cr.text;
            resultView.setTextColor(getColor(R.color.primary));
            resultView.setText(text);
            resultLabelView.setText(formula.resultLabel == null ? "" : formula.resultLabel);
            HistoryStore.add(this, BuiltinEngine.bracketExpression(formula, args), text, formula.title, formula.code, settings.memoryLimit);
        } catch (EvalException e) {
            resultView.setTextColor(getColor(R.color.danger));
            resultView.setText(e.getMessage());
            resultLabelView.setText("Вычисление не выполнено");
        } catch (Exception e) {
            resultView.setTextColor(getColor(R.color.danger));
            resultView.setText("Ошибка вычисления");
        }
    }

    private void insertToCalculator(boolean formulaExpression) {
        List<String> args = collectArgs(false);
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (!formulaExpression) {
            i.putExtra("selected_code", formula.code);
            i.putExtra("expression", BuiltinEngine.bracketExpression(formula, args));
            i.putExtra("auto_calculate", true);
        } else {
            String expr = BuiltinEngine.substitutedExpression(formula, args, settings);
            if (expr != null && !expr.trim().isEmpty()) {
                i.putExtra("selected_code", 0);
                i.putExtra("expression", expr);
            } else {
                i.putExtra("selected_code", formula.code);
                i.putExtra("expression", BuiltinEngine.bracketExpression(formula, args));
            }
        }
        startActivity(i);
    }

    private void showLiterature() {
        List<String> refs = LiteratureRepository.get(this).referencesFor(formula.code);
        StringBuilder sb = new StringBuilder();
        for (String s : refs) sb.append("• ").append(s).append("\n\n");
        new AlertDialog.Builder(this)
                .setTitle("Литература")
                .setMessage(sb.toString().trim())
                .setPositiveButton("Закрыть", null)
                .show();
    }
}
