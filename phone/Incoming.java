package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.UUID;

final class Incoming {
    final String id = UUID.randomUUID().toString();
    final LinkedHashSet<Uri> files = new LinkedHashSet<>();
    final String text;

    Incoming(Intent in) {
        LinkedHashSet<String> words = new LinkedHashSet<>();
        if (Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) {
            ArrayList<Uri> streams = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (streams != null) for (Uri uri : streams) add(uri);
            ArrayList<CharSequence> many = in.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT);
            if (many != null) for (CharSequence s : many) if (s != null) words.add(s.toString());
        } else add(in.getParcelableExtra(Intent.EXTRA_STREAM));
        if (words.isEmpty()) {
            CharSequence shared = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared != null) words.add(shared.toString());
        }
        ClipData clip = in.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
            ClipData.Item item = clip.getItemAt(i);
            if (item.getText() != null) words.add(item.getText().toString());
            Uri uri = item.getUri();
            if (uri != null && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) words.add(uri.toString());
            else add(uri);
        }
        text = String.join("\n", words);
        String issue = Shares.issue(files.size(), text);
        if (!issue.isEmpty()) throw new IllegalArgumentException(issue);
        if (text.trim().isEmpty() && files.isEmpty()) throw new IllegalArgumentException("Nothing to share");
    }

    private void add(Uri uri) {
        if (uri == null) return;
        if (!"content".equals(uri.getScheme())) throw new IllegalArgumentException("Choose a shared file");
        files.add(uri);
    }
}
