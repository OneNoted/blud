package io.github.onenoted.blud;

import android.system.ErrnoException;
import android.system.OsConstants;

final class Wire {
    static final int UNKNOWN = 1, CLOSED = 2, SILENT = 3, UNTRUSTED = 4, NONE = 5, BROKEN = 6;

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
}
