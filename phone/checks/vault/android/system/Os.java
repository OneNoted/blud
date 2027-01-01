package android.system;

import java.io.FileDescriptor;

public class Os {
    public static FileDescriptor open(String name, int flags, int mode) throws ErrnoException { return new FileDescriptor(); }
    public static void fsync(FileDescriptor fd) { }
    public static void close(FileDescriptor fd) { }
}
