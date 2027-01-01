package io.github.onenoted.blud;

final class Updates {
    private final Blud on;
    private String offer;
    private boolean checking;
    private int percent = -1;

    Updates(Blud on) { this.on = on; }

    boolean supported() { return Measure.PUBLISHED; }

    void add(Choices.Menu menu) {
        menu.row("download", offer == null ? "Check for updates" : "Update to " + offer.split("\n")[1], () -> {
            if (offer == null) Newer.look(on, true); else show();
        });
        boolean looks = on.getSharedPreferences("newer", 0).getBoolean("looks", true);
        menu.row("", "Check automatically", "", looks, () -> Newer.looks(on, !looks));
    }

    private void show() {
        if (offer == null) return;
        String[] parts = offer.split("\n", 4);
        String size = android.text.format.Formatter.formatShortFileSize(on, Long.parseLong(parts[2]));
        on.choices.confirm("blud " + parts[1] + " · " + size, parts.length > 3 ? parts[3] : "A newer version is ready.", "Install", () -> Newer.get(on), null);
    }

    void change(String text) {
        String[] parts = text.split("\n", 2);
        if ("got".equals(parts[0])) {
            int next = Integer.parseInt(parts[1]);
            if (percent != next) on.note("Downloading blud · " + next + "%");
            percent = next;
            return;
        }
        if ("here".equals(parts[0])) {
            if (checking || !text.equals(offer)) {
                offer = text;
                if (checking) show();
                else on.choices.note("Update available", "Review", this::show);
            }
            checking = false;
            return;
        }
        if ("looking".equals(text)) { checking = true; return; }
        if (percent >= 0) { percent = -1; on.choices.dismiss(false); }
        String info = switch (parts[0]) {
            case "latest" -> "You have the latest version";
            case "missed" -> "Could not check for updates";
            case "failed" -> parts[1];
            default -> "";
        };
        if (!info.isEmpty()) { checking = false; on.note(info); }
    }
}
