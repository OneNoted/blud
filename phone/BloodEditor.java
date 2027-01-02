package org.bloodlang.ui;

import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputContentInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import io.github.onenoted.blud.Blud;
import io.github.onenoted.blud.R;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import static java.nio.charset.StandardCharsets.UTF_8;

final class BloodEditor extends FrameLayout {
    private final BloodView owner;
    private final InputMethodManager ime;
    private Line line;
    private float touchX, touchY;
    private long touchedAt;
    private final RectF lid = new RectF();
    private final Path cut = new Path();
    private float density = 1;
    private Object backs;

    BloodEditor(BloodView view) {
        super(view.getContext());
        owner = view;
        ime = getContext().getSystemService(InputMethodManager.class);
        view.setOnTouchListener((touched, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchX = event.getRawX();
                touchY = event.getRawY();
                touchedAt = event.getEventTime();
            }
            return false;
        });
        setVisibility(GONE);
    }

    long fieldId() { return line == null ? 0 : line.id; }
    boolean password() { return line != null && line.secret; }
    Editable getText() { return line.getText(); }
    int getSelectionStart() { return line.getSelectionStart(); }
    int getSelectionEnd() { return line.getSelectionEnd(); }
    boolean hasSelection() { return line != null && line.hasSelection(); }
    Layout getLayout() { return line.getLayout(); }
    int getTotalPaddingLeft() { return line.getTotalPaddingLeft() - line.getScrollX(); }
    int getTotalPaddingTop() { return line.getTotalPaddingTop() - line.getScrollY(); }
    @Override public boolean canScrollHorizontally(int direction) { return line != null && line.canScrollHorizontally(direction); }
    boolean smoothsImeStep() { return line != null && line.smooth; }
    boolean forwardsArrows() { return line != null && line.forward; }
    boolean beginImeMove() { return false; }
    void commitImeMove(boolean moving) {}
    void afterTyping(Runnable action) {
        if (line != null) line.flush();
        action.run();
    }

    private void closes() { owner.postEvent(155, null); }

    private void menu(boolean open) {
        if (Build.VERSION.SDK_INT < 33 || open == (backs != null) || !(getContext() instanceof android.app.Activity on)) return;
        android.window.OnBackInvokedDispatcher to = on.getOnBackInvokedDispatcher();
        if (open) {
            android.window.OnBackInvokedCallback call = this::closes;
            to.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, call);
            backs = call;
        } else {
            to.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backs);
            backs = null;
        }
    }

    private void covers(JSONArray at) throws JSONException {
        RectF next = new RectF();
        if (at != null && at.length() == 5) {
            float x = density * (float) at.getDouble(0), y = density * (float) at.getDouble(1);
            next.set(x, y, x + density * (float) at.getDouble(2), y + density * (float) at.getDouble(3));
        }
        if (next.equals(lid)) return;
        lid.set(next);
        cut.rewind();
        if (!lid.isEmpty()) cut.addRoundRect(lid, density * (float) at.getDouble(4), density * (float) at.getDouble(4), Path.Direction.CW);
        invalidate();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return (lid.isEmpty() || event.getActionMasked() != MotionEvent.ACTION_DOWN) && super.dispatchTouchEvent(event);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (lid.isEmpty()) { super.dispatchDraw(canvas); return; }
        int saved = canvas.save();
        canvas.translate(-getX(), -getY());
        canvas.clipOutPath(cut);
        canvas.translate(getX(), getY());
        super.dispatchDraw(canvas);
        canvas.restoreToCount(saved);
    }

    private void retire(boolean close) {
        if (line == null) return;
        Line old = line;
        line = null;
        if (close) ime.hideSoftInputFromWindow(getWindowToken(), 0);
        removeView(old);
        lid.setEmpty();
        menu(false);
        old.getText().clear();
        owner.editorReady(0);
        setVisibility(GONE);
    }

    void sync(byte[] state, float density, Typeface font, Typeface medium) {
        if (state == null || state.length == 0) { retire(true); return; }
        ByteBuffer data = ByteBuffer.wrap(state).order(ByteOrder.LITTLE_ENDIAN);
        long id = data.getLong(0), epoch = data.getLong(8);
        boolean fresh = line == null || line.id != id || line.epoch != epoch;
        int infoAt = state.length - 12 - data.getInt(state.length - 4);
        int start = 96 + data.getInt(84);
        int x = Math.round(density * data.getFloat(24)), y = Math.round(density * data.getFloat(28));
        int w = Math.round(density * data.getFloat(32)), h = Math.round(density * data.getFloat(36));
        int left = Math.round(density * data.getFloat(40)) - x, top = Math.round(density * data.getFloat(44)) - y;
        this.density = density;
        if (!lid.isEmpty() && (getX() != x || getY() != y)) invalidate();
        setX(x);
        setY(y);
        if (getLayoutParams().width != w || getLayoutParams().height != h) setLayoutParams(new LayoutParams(w, h));
        setClipBounds(new Rect(left, top, left + Math.round(density * data.getFloat(48)), top + Math.round(density * data.getFloat(52))));
        if (fresh) {
            retire(false);
            line = new Line(id, epoch, data.getInt(72), data.getInt(76));
            setVisibility(VISIBLE);
            addView(line, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        }
        float size = density * data.getFloat(56);
        int pitch = Math.round(density * data.getFloat(60));
        if (line.getTypeface() != font || line.getTextSize() != size || line.getLineHeight() != pitch) {
            line.setTypeface(font);
            line.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            line.setLineHeight(pitch);
        }
        int ink = 0xff000000 | data.getInt(64), hintInk = 0xff000000 | data.getInt(80);
        if (line.getCurrentTextColor() != ink) line.setTextColor(ink);
        if (line.getCurrentHintTextColor() != hintInk) line.setHintTextColor(hintInk);
        String hint = new String(state, 96, start - 96, UTF_8);
        if (!TextUtils.equals(line.getHint(), hint)) line.setHint(hint);
        if (data.getLong(state.length - 12) >= line.sent && !line.pending) {
            try {
                line.apply(data, start, infoAt);
            } catch (JSONException failure) {
                Blud.inputFault(failure);
                retire(true);
                return;
            }
        }
        if (line.secret) java.util.Arrays.fill(state, (byte) 0);
        if (fresh) {
            line.requestFocus();
            Line live = line;
            post(() -> { if (line == live) ime.showSoftInput(live, InputMethodManager.SHOW_IMPLICIT); });
        }
    }

    private final class Line extends EditText {
        final long id, epoch;
        final boolean secret, many, forward, smooth, swipe;
        boolean applying, pending, changed, ready, took, covered, opened;
        int from, to, batches, height, swaps;
        long sent;
        String chat = "", room = "", info = "";
        float down, across;
        InputConnection keyboard;

        Line(long id, long epoch, int kind, int action) {
            super(BloodEditor.this.getContext(), null, 0, R.style.PenText);
            this.id = id;
            this.epoch = epoch;
            secret = kind == 2;
            many = kind == 1;
            forward = (action & 0x08000000) != 0;
            smooth = (action & 0x00800000) != 0;
            swipe = (action & 0x02000000) != 0;
            setSaveEnabled(false);
            setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setBackground(null);
            setPadding(0, 0, 0, 0);
            setIncludeFontPadding(false);
            setGravity(Gravity.START | (many ? Gravity.TOP : Gravity.CENTER_VERTICAL));
            setSingleLine(!many);
            setInputType(switch (kind) {
                case 2 -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                case 3 -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
                case 4 -> InputType.TYPE_CLASS_NUMBER;
                case 5 -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
                case 6 -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
                case 8 -> InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
                case 9 -> InputType.TYPE_CLASS_PHONE;
                default -> InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT |
                        (many ? InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES : 0);
            });
            setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | (secret ? EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING : 0) |
                    switch (action & 255) {
                        case 1 -> EditorInfo.IME_ACTION_NEXT;
                        case 2 -> EditorInfo.IME_ACTION_SEND;
                        case 3 -> EditorInfo.IME_ACTION_NONE;
                        case 4 -> EditorInfo.IME_ACTION_SEARCH;
                        case 5 -> EditorInfo.IME_ACTION_GO;
                        default -> EditorInfo.IME_ACTION_DONE;
                    });
            setOnEditorActionListener((view, which, event) -> {
                if (line != this || many) return false;
                if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) {
                    flush();
                    owner.editorEvent(261, 0, 0, header(0).array());
                }
                return true;
            });
            addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence old, int start, int count, int after) {
                    if (applying || line != Line.this) return;
                    from = bytes(start);
                    to = bytes(start + count);
                }
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                    if (applying || line != Line.this) return;
                    String inserted = text.subSequence(start, start + count).toString();
                    if (inserted.indexOf('\ufffc') >= 0) info = "";
                    event('r', from, to, inserted.getBytes(UTF_8));
                    changed = true;
                    schedule();
                }
                @Override public void afterTextChanged(Editable text) {}
            });
        }

        private void meetTouch() {
            if (line != this || covered || android.os.SystemClock.uptimeMillis() - touchedAt > 1500) return;
            int[] corner = new int[2];
            getLocationOnScreen(corner);
            float x = touchX - corner[0], y = touchY - corner[1];
            touchedAt = 0;
            if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight()) return;
            int at = getOffsetForPosition(x, y);
            if (at >= 0 && at <= length()) setSelection(at);
        }

        private ByteBuffer header(int extra) {
            return ByteBuffer.allocate(16 + extra).order(ByteOrder.LITTLE_ENDIAN).putLong(id).putLong(epoch);
        }

        private void event(int op, int a, int b, byte[] payload) {
            if (line != this || applying) return;
            owner.editorEvent(260, a, b, header(9 + payload.length).putLong(++sent).put((byte) (op | (swaps & 1) << 7)).put(payload).array());
        }

        private int bytes(int at) {
            return at <= 0 ? 0 : getText().subSequence(0, at).toString().getBytes(UTF_8).length;
        }

        @Override protected void onSelectionChanged(int start, int end) {
            super.onSelectionChanged(start, end);
            schedule();
        }

        private void schedule() {
            if (applying || line != this || pending) return;
            pending = true;
            post(this::flush);
        }

        private void flush() {
            if (line != this || !pending || batches != 0 || applying) return;
            pending = false;
            int a = BaseInputConnection.getComposingSpanStart(getText());
            int b = BaseInputConnection.getComposingSpanEnd(getText());
            byte[] marked = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(bytes(a)).putInt(bytes(b)).array();
            event(changed ? 'm' : 's', bytes(getSelectionStart()), bytes(getSelectionEnd()), marked);
            changed = false;
        }

        @Override public void onBeginBatchEdit() { super.onBeginBatchEdit(); batches++; }
        @Override public void onEndBatchEdit() {
            super.onEndBatchEdit();
            if (batches > 0) batches--;
            if (batches == 0) { schedule(); flush(); }
        }

        private int chars(byte[] data, int start, int length) {
            return length < 0 ? -1 : new String(data, start, length, UTF_8).length();
        }

        void apply(ByteBuffer data, int start, int infoAt) throws JSONException {
            byte[] state = data.array();
            String next = new String(state, infoAt, state.length - 12 - infoAt, UTF_8);
            boolean metadata = !info.equals(next), told = !secret || info.isEmpty();
            boolean replace = told && !TextUtils.equals(getText(), new String(state, start, infoAt - start, UTF_8));
            int a = chars(state, start, data.getInt(16)), b = chars(state, start, data.getInt(20));
            boolean selection = told && (a != getSelectionStart() || b != getSelectionEnd());
            if (!replace && !selection && !metadata) return;
            applying = true;
            try {
                JSONObject spec = new JSONObject(next);
                chat = spec.optString("chat");
                room = spec.optString("room");
                if (replace) setText(new String(state, start, infoAt - start, UTF_8));
                boolean takes = spec.optBoolean("took");
                if (takes && !took && replace && !info.isEmpty()) pour(0xff000000 | spec.optInt("ghost"));
                took = takes;
                swaps = spec.optInt("swaps");
                covered = spec.optBoolean("covered");
                covers(spec.optJSONArray("lid"));
                opened = spec.optBoolean("menu");
                menu(opened);
                if (metadata || replace) marks(spec.getJSONArray("marks"));
                if (replace || selection) setSelection(a, b);
                info = next;
                if (secret) return;
                int left = chars(state, start, spec.getInt("start")), right = chars(state, start, spec.getInt("end"));
                if (keyboard != null && (left != BaseInputConnection.getComposingSpanStart(getText()) ||
                        right != BaseInputConnection.getComposingSpanEnd(getText()))) {
                    if (left < 0) keyboard.finishComposingText();
                    else keyboard.setComposingRegion(left, right);
                }
                if (hasFocus()) ime.updateSelection(this, a, b, left, right);
            } finally { applying = false; }
        }

        private void pour(int ghost) {
            if (!ValueAnimator.areAnimatorsEnabled()) return;
            ValueAnimator flow = ValueAnimator.ofFloat(0, 1).setDuration(460);
            flow.setInterpolator(new DecelerateInterpolator(1.4f));
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            flow.addUpdateListener(now -> {
                float k = now.getAnimatedFraction() < 1 ? (float) now.getAnimatedValue() : 1;
                if (k >= 1 || line != this) {
                    getPaint().setShader(null);
                    setLayerType(LAYER_TYPE_NONE, null);
                } else {
                    float wide = Math.max(getWidth(), 1), band = Math.max(wide * 0.35f, 60), lag = wide * 0.3f;
                    float slope = lag / Math.max(getLineHeight(), 1), head = k * (wide + band + lag * getLineCount());
                    float a = (head - band) / (1 + slope * slope), b = head / (1 + slope * slope);
                    getPaint().setShader(new LinearGradient(a, a * slope, b, b * slope, getCurrentTextColor(), ghost, Shader.TileMode.CLAMP));
                }
                invalidate();
            });
            flow.start();
        }

        private void marks(JSONArray marks) throws JSONException {
            Editable text = getText();
            int k = 0;
            for (int i = 0; i < text.length() && k < marks.length(); i++) {
                if (text.charAt(i) != '\ufffc') continue;
                JSONObject mark = marks.getJSONObject(k++);
                String key = mark.getString("key"), name = mark.getString("name");
                Token[] shown = text.getSpans(i, i + 1, Token.class);
                if (shown.length == 1 && shown[0].key.equals(key) && shown[0].name.equals(name)) continue;
                for (Token old : shown) text.removeSpan(old);
                text.setSpan(new Token(key, name), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        @Override public boolean onKeyPreIme(int code, android.view.KeyEvent event) {
            if (code != android.view.KeyEvent.KEYCODE_BACK || !opened || Build.VERSION.SDK_INT >= 33) return super.onKeyPreIme(code, event);
            if (event.getAction() == android.view.KeyEvent.ACTION_UP && !event.isCanceled()) closes();
            return true;
        }

        @Override public InputConnection onCreateInputConnection(EditorInfo out) {
            InputConnection connection = super.onCreateInputConnection(out);
            if (connection == null || line != this) return null;
            keyboard = connection;
            if (!chat.isEmpty()) out.contentMimeTypes = new String[]{"image/*"};
            return new InputConnectionWrapper(connection, false) {
                @Override public void closeConnection() {
                    if (keyboard == connection) keyboard = null;
                    super.closeConnection();
                }
                @Override public boolean commitContent(InputContentInfo content, int flags, Bundle extras) {
                    if (line != Line.this || keyboard != connection || chat.isEmpty() || content == null ||
                            !content.getDescription().hasMimeType("image/*") || !"content".equals(content.getContentUri().getScheme())) return false;
                    flush();
                    return Blud.keyboardImage(owner, room, chat, content, (flags & INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0);
                }
                @Override public boolean finishComposingText() {
                    boolean done = super.finishComposingText();
                    schedule();
                    return done;
                }
                @Override public boolean setComposingRegion(int start, int end) {
                    boolean done = super.setComposingRegion(start, end);
                    schedule();
                    return done;
                }
            };
        }

        @Override public boolean onTextContextMenuItem(int id) {
            if (line != this) return false;
            int op = switch (id) {
                case android.R.id.cut -> 'x';
                case android.R.id.copy -> 'c';
                case android.R.id.paste -> 'v';
                case android.R.id.pasteAsPlainText -> 'p';
                case android.R.id.undo -> 'z';
                case android.R.id.redo -> 'y';
                default -> 0;
            };
            if (op == 0) return super.onTextContextMenuItem(id);
            if (secret) return op == 'v' || op == 'p' ? super.onTextContextMenuItem(android.R.id.pasteAsPlainText) : true;
            String value = "";
            if (op == 'v' || op == 'p') {
                ClipData clip = getContext().getSystemService(ClipboardManager.class).getPrimaryClip();
                if (clip == null || clip.getItemCount() == 0) return false;
                CharSequence raw = clip.getItemAt(0).getText();
                if (raw == null) {
                    android.net.Uri uri = clip.getItemAt(0).getUri();
                    if (op == 'p' || chat.isEmpty() || uri == null || !"content".equals(uri.getScheme()) ||
                            !clip.getDescription().hasMimeType("image/*")) return false;
                    flush();
                    return Blud.keyboardImage(owner, room, chat, new InputContentInfo(uri, clip.getDescription(), null), false);
                }
                value = raw.toString();
            }
            flush();
            event(op, bytes(getSelectionStart()), bytes(getSelectionEnd()), value.getBytes(UTF_8));
            return true;
        }

        @Override public boolean onKeyShortcut(int key, KeyEvent event) {
            if (event.isCtrlPressed()) {
                int id = switch (key) {
                    case KeyEvent.KEYCODE_X -> android.R.id.cut;
                    case KeyEvent.KEYCODE_C -> android.R.id.copy;
                    case KeyEvent.KEYCODE_V -> event.isShiftPressed() ? android.R.id.pasteAsPlainText : android.R.id.paste;
                    case KeyEvent.KEYCODE_Z -> event.isShiftPressed() ? android.R.id.redo : android.R.id.undo;
                    case KeyEvent.KEYCODE_Y -> android.R.id.redo;
                    default -> 0;
                };
                if (id != 0) return onTextContextMenuItem(id);
            }
            return super.onKeyShortcut(key, event);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                down = hasSelection() ? Float.NaN : event.getY();
                across = event.getX();
            }
            boolean handled = super.onTouchEvent(event);
            if (event.getActionMasked() != MotionEvent.ACTION_UP || line != this) return handled;
            int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            float dy = event.getY() - down;
            if (swipe && getScrollY() == 0 && dy > 3 * slop) owner.editorDismiss(id);
            if (!chat.isEmpty() && event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout()
                    && Math.hypot(event.getX() - across, dy) < slop) {
                int x = (int) event.getX() + getScrollX() - getTotalPaddingLeft();
                int y = (int) event.getY() + getScrollY() - getTotalPaddingTop();
                for (Token token : getText().getSpans(0, length(), Token.class)) {
                    if (token.key.isEmpty() || !token.rect.contains(x, y)) continue;
                    flush();
                    event('o', 0, 0, token.key.getBytes(UTF_8));
                    break;
                }
            }
            return handled;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (line != this) return;
            if (!ready) { ready = true; owner.editorReady(id); post(this::meetTouch); }
            if (!many || getLayout() == null) return;
            int h = Math.round((getLayout().getHeight() / getResources().getDisplayMetrics().density + 8) * 16);
            if (height != h) { height = h; owner.editorEvent(262, h, 0, header(0).array()); }
        }
    }

    private static final class Token extends ReplacementSpan {
        final String key, name;
        final Rect rect = new Rect();
        private final RectF plate = new RectF();
        Token(String key, String name) {
            this.key = key;
            this.name = name;
            if (Build.VERSION.SDK_INT >= 30) setContentDescription(name);
        }
        private static float air(Paint paint) { return paint.getTextSize() * 0.36f; }
        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt metrics) {
            return Math.round(paint.measureText(name) + 2 * air(paint));
        }
        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            int w = getSize(paint, text, start, end, null), ink = paint.getColor();
            rect.set((int) x, top, (int) x + w, bottom);
            Paint.FontMetrics size = paint.getFontMetrics();
            plate.set(x, y + size.ascent * 0.94f, x + w, y + size.descent * 0.94f);
            paint.setColor(ink & 0xffffff | 0x1c000000);
            canvas.drawRoundRect(plate, paint.getTextSize() * 0.34f, paint.getTextSize() * 0.34f, paint);
            paint.setColor(ink);
            canvas.drawText(name, x + air(paint), y, paint);
        }
    }
}
