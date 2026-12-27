package org.bloodlang.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spanned;
import android.text.style.CharacterStyle;
import android.text.style.ForegroundColorSpan;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;

/** Android owns the live Editable, including its composing spans and undo history. */
final class BloodEditor extends EditText {
    private final BloodView owner;
    private final InputMethodManager ime;
    private long field, revision;
    private int kind, action;
    private boolean updating;
    private float density;
    private int lastHeight;
    private int lastFace;
    private float lastSize, lastLine;
    private int most;
    private byte[] lastMarks = new byte[0];
    private String marked = "";

    /** One piece of the text on a plate. It keeps its letters' width, so nothing around it moves. */
    private final class Chip extends ReplacementSpan {
        final String words;
        final boolean picture;
        final int ink, plate;

        Chip(String words, boolean picture, int ink, int plate) {
            this.words = words;
            this.picture = picture;
            this.ink = ink;
            this.plate = plate;
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt font) {
            if (font != null) paint.getFontMetricsInt(font);
            return Math.round(paint.measureText(text, start, end));
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            float wide = paint.measureText(text, start, end), edge = paint.measureText("["), dp = density;
            float high = Math.min(bottom - top, lastLine);
            int had = paint.getColor();
            Paint.Style style = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(plate);
            canvas.drawRoundRect(x + 3 * dp, top + dp, x + wide - 3 * dp, top + high - dp, 4 * dp, 4 * dp, paint);
            paint.setColor(ink);
            if (picture) {
                float px = x + 6 * dp, py = top + high / 2 - 4.5f * dp;
                canvas.drawRoundRect(px, py, px + 10 * dp, py + 9 * dp, 2 * dp, 2 * dp, paint);
                paint.setColor(plate);
                canvas.drawRoundRect(px + 1.2f * dp, py + 1.2f * dp, px + 8.8f * dp, py + 7.8f * dp, dp, dp, paint);
                paint.setColor(ink);
                canvas.drawCircle(px + 3.4f * dp, py + 3.4f * dp, dp, paint);
                canvas.drawRoundRect(px + 2.2f * dp, py + 5.6f * dp, px + 8 * dp, py + 7 * dp, 0.7f * dp, 0.7f * dp, paint);
            }
            if (end - start > 2) canvas.drawText(text, start + 1, end - 1, x + edge, y, paint);
            paint.setColor(had);
            paint.setStyle(style);
        }
    }

    BloodEditor(BloodView owner) {
        super(owner.getContext());
        this.owner = owner;
        ime = getContext().getSystemService(InputMethodManager.class);
        setBackground(null);
        setPadding(0, 0, 0, 0);
        setMinWidth(0);
        setMinHeight(0);
        setIncludeFontPadding(false);
        setSaveEnabled(false);
        setPaintFlags(getPaintFlags() | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
        setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        setVisibility(GONE);
        setOnEditorActionListener((v, code, event) -> {
            if (action == 3 && (event == null || !event.isCtrlPressed())) return false;
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) submit();
            return true;
        });
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo info) {
        InputConnection connection = super.onCreateInputConnection(info);
        // TextView adds NO_ENTER_ACTION for every multiline input.
        if (action != 3) info.imeOptions &= ~EditorInfo.IME_FLAG_NO_ENTER_ACTION;
        if (kind != 5 || connection == null) return connection;
        long target = field, version = revision;
        return new InputConnectionWrapper(connection, false) {
            private boolean send(CharSequence text) {
                if (field == target && revision == version && kind == 5) terminal(text.toString());
                return true;
            }
            @Override public boolean commitText(CharSequence text, int cursor) { return send(text); }
            @Override public boolean setComposingText(CharSequence text, int cursor) { return true; }
            @Override public boolean deleteSurroundingText(int before, int after) {
                StringBuilder erased = new StringBuilder();
                for (int i = 0; i < Math.min(256, before); i++) erased.append('\u007f');
                return send(erased);
            }
            @Override public boolean deleteSurroundingTextInCodePoints(int before, int after) {
                return deleteSurroundingText(before, after);
            }
        };
    }

    private void terminal(String text) {
        if (text.isEmpty()) return;
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        owner.editorEvent(260, bytes.length, bytes.length, header(bytes.length).put(bytes).array());
    }

    // Gboard may still have edits in transit when Android delivers a tap
    // or Ctrl+Enter. Keep the action behind a short burst of edits.
    private long lastEdit;
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();

    void afterTyping(Runnable action) {
        if (pending.isEmpty()) {
            long elapsed = android.os.SystemClock.uptimeMillis() - lastEdit;
            long delay = ViewConfiguration.getTapTimeout() - elapsed;
            if (field == 0 || delay <= 0) {
                action.run();
                return;
            }
            postDelayed(() -> {
                while (!pending.isEmpty()) pending.removeFirst().run();
            }, delay);
        }
        pending.addLast(action);
    }

    private void submit() {
        long id = field, version = revision;
        afterTyping(() -> {
            if (isAttachedToWindow() && field == id && revision == version) submitCurrent();
        });
    }

    private void submitCurrent() {
        publish();
        owner.editorEvent(261, action, 0, header(0).array());
        if (action == 1) owner.tab(false);
        if (action == 0) ime.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if ((code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) && (action != 3 || event.isCtrlPressed())) {
            if (event.getRepeatCount() == 0) submit();
            return true;
        }
        if (kind == 5) {
            if (code == KeyEvent.KEYCODE_DEL) { terminal("\u007f"); return true; }
            int scalar = event.getUnicodeChar();
            if (scalar > 0 && Character.isValidCodePoint(scalar)) {
                terminal(new String(Character.toChars(scalar)));
                return true;
            }
        }
        return super.onKeyDown(code, event);
    }

    private ByteBuffer header(int extra) {
        return ByteBuffer.allocate(16 + extra).order(ByteOrder.LITTLE_ENDIAN).putLong(field).putLong(revision);
    }

    @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
        super.onTextChanged(text, start, before, count);
        if (field != 0 && !updating) lastEdit = android.os.SystemClock.uptimeMillis();
        if (field != 0 && !updating && before > 0 && whole()) return;
        if (field != 0 && kind == 1) requestLayout();
        publish();
    }

    @Override protected void onSelectionChanged(int start, int end) {
        super.onSelectionChanged(start, end);
        publish();
    }

    long fieldId() { return field; }

    void hideKeyboard() { ime.hideSoftInputFromWindow(getWindowToken(), 0); }

    boolean password() { return kind == 2 || kind == 5 || kind == 6; }

    private void publish() {
        if (kind == 5 || field == 0 || updating || getSelectionStart() < 0 || getSelectionEnd() < 0) return;
        String text = getText().toString();
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int anchor = text.substring(0, getSelectionStart()).getBytes(StandardCharsets.UTF_8).length;
        int caret = text.substring(0, getSelectionEnd()).getBytes(StandardCharsets.UTF_8).length;
        owner.editorEvent(260, anchor, caret, header(bytes.length).put(bytes).array());
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (field == 0 || kind != 1 || getLayout() == null) return;
        int height = Math.round(16 * getLayout().getHeight() / density) + 128;
        if (height == lastHeight) return;
        lastHeight = height;
        owner.editorEvent(262, height, 0, header(0).array());
    }

    @Override public void scrollTo(int x, int y) {
        super.scrollTo(x, kind == 1 && getLayout() != null && getLayout().getHeight() <= most ? 0 : y);
    }

    /** A piece that lost a letter goes as a whole, as one deletion. */
    private boolean whole() {
        Editable text = getText();
        for (Chip one : text.getSpans(0, text.length(), Chip.class)) {
            int from = text.getSpanStart(one), to = text.getSpanEnd(one);
            if (from < 0 || text.subSequence(from, to).toString().equals(one.words)) continue;
            text.removeSpan(one);
            if (to <= from) continue;
            text.delete(from, to);
            return true;
        }
        return false;
    }

    private static int place(byte[] all, int at) { return new String(all, 0, Math.max(0, Math.min(at, all.length)), StandardCharsets.UTF_8).length(); }

    private void mark(byte[] bytes, int length, int count, int ink, int plate) {
        byte[] marks = java.util.Arrays.copyOfRange(bytes, 84, 96 + length + 12 * count);
        if (count == 0 && marked.isEmpty()) return;
        String now = getText().toString();
        if (java.util.Arrays.equals(marks, lastMarks) && now.equals(marked)) return;
        byte[] all = java.util.Arrays.copyOfRange(bytes, 96, 96 + length);
        if (!now.equals(new String(all, StandardCharsets.UTF_8))) return;
        lastMarks = marks;
        marked = count == 0 ? "" : now;
        Editable text = getText();
        ByteBuffer data = ByteBuffer.wrap(bytes, 96 + length, 12 * count).order(ByteOrder.LITTLE_ENDIAN);
        java.util.ArrayList<CharacterStyle> had = new java.util.ArrayList<>();
        for (CharacterStyle one : text.getSpans(0, text.length(), CharacterStyle.class)) if (one instanceof Chip || one instanceof Tint) had.add(one);
        for (int i = 0; i < count; i++) {
            int from = place(all, data.getInt()), to = place(all, data.getInt()), kind = data.getInt();
            if (to <= from) continue;
            CharacterStyle same = null;
            for (CharacterStyle one : had) if (text.getSpanStart(one) == from && text.getSpanEnd(one) == to && (kind == 0 ? one instanceof Tint && ((Tint)one).getForegroundColor() == ink : one instanceof Chip && ((Chip)one).ink == ink && ((Chip)one).plate == plate && ((Chip)one).picture == (kind == 2))) same = one;
            if (same != null) had.remove(same);
            else text.setSpan(kind == 0 ? new Tint(ink) : new Chip(now.substring(from, to), kind == 2, ink, plate), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (CharacterStyle one : had) text.removeSpan(one);
    }

    private static final class Tint extends ForegroundColorSpan {
        Tint(int ink) { super(ink); }
    }

    private void configure(int face, float size, float line, Typeface font) {
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT;
        if (kind == 1) type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if (password()) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        if (kind == 6) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (kind == 3) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
        if (kind == 4) type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        setSingleLine(kind != 1);
        setInputType(type);
        int[] actions = { EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_NEXT,
                EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_NONE };
        setImeOptions(actions[action] | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | (password() ? EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING : 0));
        setImportantForAutofill(password() ? IMPORTANT_FOR_AUTOFILL_NO : IMPORTANT_FOR_AUTOFILL_AUTO);
        setGravity(Gravity.START | (kind == 1 ? Gravity.TOP : Gravity.CENTER_VERTICAL));
        int[] weights = {400, 500, 600, 700, 400, 300, 400};
        Typeface base = face == 4 || face == 6 ? Typeface.MONOSPACE : Typeface.SANS_SERIF;
        setTypeface(font != null ? font : Typeface.create(base, face < weights.length ? weights[face] : 400, false));
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        setLineHeight(Math.round(line));
        lastFace = face;
        lastSize = size;
        lastLine = line;
    }

    void sync(byte[] bytes, float scale, Typeface font) {
        if (bytes == null) {
            if (field == 0) return;
            field = 0;
            ime.hideSoftInputFromWindow(getWindowToken(), 0);
            setVisibility(GONE);
            setText("");
            owner.requestFocus();
            return;
        }
        density = scale;
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        long id = data.getLong(), version = data.getLong();
        int anchor = data.getInt(), caret = data.getInt();
        int x = px(data), y = px(data), w = px(data), h = px(data);
        int left = px(data) - x, top = px(data) - y;
        setClipBounds(new Rect(left, top, left + px(data), top + px(data)));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams)getLayoutParams();
        if (params.width != w || params.height != h) {
            params.width = w;
            params.height = h;
            setLayoutParams(params);
        }
        setX(x);
        setY(y);
        float size = data.getFloat() * scale, line = data.getFloat() * scale;
        int color = data.getInt() | 0xff000000, face = data.getInt();
        int keyboard = data.getInt(), enter = data.getInt();
        most = Math.round((keyboard >>> 8) * scale) + 1;
        keyboard &= 255;
        if (getCurrentTextColor() != color) setTextColor(color);
        boolean changed = field != id || keyboard != kind || action != enter;
        // An echo, even one several frames old, must never reset the live Editable.
        int length = ByteBuffer.wrap(bytes, 80, 16).order(ByteOrder.LITTLE_ENDIAN).getInt();
        ByteBuffer more = ByteBuffer.wrap(bytes, 84, 12).order(ByteOrder.LITTLE_ENDIAN);
        int count = more.getInt(), ink = more.getInt() | 0xff000000, plate = more.getInt() | 0xff000000;
        int told = 96 + length + 12 * count;
        if (bytes.length >= told + 4) {
            int faint = ByteBuffer.wrap(bytes, told, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() | 0xff000000;
            String words = new String(bytes, told + 4, bytes.length - told - 4, StandardCharsets.UTF_8);
            if (getCurrentHintTextColor() != faint) setHintTextColor(faint);
            if (getHint() == null || !words.contentEquals(getHint())) setHint(words);
        }
        if (!changed && revision == version) {
            mark(bytes, length, count, ink, plate);
            if (face != lastFace || size != lastSize || line != lastLine || font != null && font != getTypeface()) {
                configure(face, size, line, font);
            }
            return;
        }
        updating = true;
        field = id;
        revision = version;
        kind = keyboard;
        action = enter;
        BaseInputConnection.removeComposingSpans(getText());
        configure(face, size, line, font);
        setText(new String(bytes, 96, length, StandardCharsets.UTF_8));
        marked = "";
        lastMarks = new byte[0];
        mark(bytes, length, count, ink, plate);
        setSelection(new String(bytes, 96, anchor, StandardCharsets.UTF_8).length(),
                new String(bytes, 96, caret, StandardCharsets.UTF_8).length());
        lastHeight = 0;
        setVisibility(VISIBLE);
        requestFocus();
        updating = false;
        ime.restartInput(this);
        if (changed) post(() -> {
            if (hasFocus()) ime.showSoftInput(this, 0);
        });
    }

    private int px(ByteBuffer data) { return Math.round(data.getFloat() * density); }
}
