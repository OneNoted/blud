package io.github.onenoted.blud;

import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

final class Wire {
    static final int UNKNOWN = 1, CLOSED = 2, SILENT = 3, UNTRUSTED = 4, NONE = 5, BROKEN = 6, FAULT = 1_000_000;

    static int kind(Throwable bad) {
        if (!Core.road()) return NONE;
        for (Throwable t = bad; t != null; t = t.getCause()) if (t instanceof java.security.cert.CertificateException || t instanceof java.security.cert.CertPathValidatorException || t instanceof javax.net.ssl.SSLPeerUnverifiedException) return UNTRUSTED;
        if (bad instanceof java.net.UnknownHostException) return UNKNOWN;
        if (bad instanceof java.net.SocketTimeoutException || bad instanceof java.net.NoRouteToHostException) return SILENT;
        if (bad instanceof java.net.ConnectException) {
            for (Throwable t = bad; t != null; t = t.getCause()) if (t instanceof ErrnoException && ((ErrnoException)t).errno != OsConstants.ECONNREFUSED) return SILENT;
            return CLOSED;
        }
        return BROKEN;
    }

    static long open(String host, int port, boolean tls) {
        Socket plain = null;
        try {
            plain = Pipe.reach(null, host, port);
            Socket line = tls ? Pipe.secure(plain, host, port) : plain;
            ParcelFileDescriptor[] pair = ParcelFileDescriptor.createSocketPair();
            InputStream from = new ParcelFileDescriptor.AutoCloseInputStream(pair[1]);
            OutputStream to = new ParcelFileDescriptor.AutoCloseOutputStream(pair[1].dup());
            carry("wire up", from, line.getOutputStream(), line);
            carry("wire down", line.getInputStream(), to, () -> {
                try { Os.shutdown(pair[1].getFileDescriptor(), OsConstants.SHUT_RDWR); } catch (ErrnoException | IllegalStateException gone) { }
                to.close();
            });
            return pair[0].detachFd();
        } catch (IOException e) {
            int kind = kind(e);
            Report.add("no line for the browser, kind " + kind + ", " + e.getClass().getName());
            shut(plain);
            return FAULT + kind;
        }
    }

    private static void carry(String name, InputStream from, OutputStream to, Closeable end) {
        new Thread(() -> {
            byte[] some = new byte[65_536];
            try {
                for (int n; (n = from.read(some)) >= 0; ) {
                    to.write(some, 0, n);
                    to.flush();
                }
            } catch (IOException closed) {
                Report.add(name + " ended");
            }
            shut(end);
            shut(from);
        }, name).start();
    }

    private static void shut(Closeable what) {
        if (what == null) return;
        try { what.close(); } catch (IOException ignored) { }
    }
}
