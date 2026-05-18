package radon;

import java.nio.CharBuffer;
import java.security.SecureRandom;
import java.util.Arrays;

public class Lr implements AutoCloseable, CharSequence {
    private static final SecureRandom d = new SecureRandom();
    private static final long a = 0L;

    private final char[] H;
    private final char[] p;
    private final int N;
    private boolean y;

    public Lr(String string) {
        this.y = false;
        if (string == null) {
            throw new IllegalArgumentException("Input string cannot be null");
        }

        this.N = string.length();
        this.H = T(Math.min(this.N, 128));
        this.p = new char[this.N];
        string.getChars(0, this.N, this.p, 0);
        d(this.p, this.H, 0, this.N);
    }

    public Lr(char[] original, char[] original2) {
        this.y = false;
        if (original == null || original2 == null) {
            throw new IllegalArgumentException("Neither encrypted value nor key can be null");
        }

        if (original2.length == 0) {
            throw new IllegalArgumentException("Encryption key cannot be empty");
        }

        this.N = original.length;
        this.p = Arrays.copyOf(original, original.length);
        this.H = Arrays.copyOf(original2, original2.length);
    }

    public static Lr r(String s) {
        return new Lr(s);
    }

    public static Lr O(String s, String s2) {
        if (s == null || s2 == null) {
            throw new IllegalArgumentException("Neither encrypted data nor key can be null");
        }

        return new Lr(s.toCharArray(), s2.toCharArray());
    }

    private static char[] T(int n) {
        char[] array = new char[n];
        for (int i = 0; i < n; ++i) {
            array[i] = (char) d.nextInt(65536);
        }
        return array;
    }

    private static void d(char[] array, char[] array2, int n, int n2) {
        for (int i = 0; i < n2; ++i) {
            int n3 = n + i;
            array[n3] ^= array2[i % array2.length];
        }
    }

    public int w() {
        n();
        return this.N;
    }

    public char p(int n) {
        n();
        if (n < 0 || n >= this.N) {
            throw new IndexOutOfBoundsException("Index: " + n + ", Length: " + this.N);
        }

        return (char) (this.p[n] ^ this.H[n % this.H.length]);
    }

    public CharSequence y(int n, int n2) {
        n();
        if (n < 0 || n2 > this.N || n > n2) {
            throw new IndexOutOfBoundsException("Invalid subsequence range: " + n + " to " + n2 + " (length: " + this.N);
        }

        int n3 = n2 - n;
        char[] array = new char[n3];
        System.arraycopy(this.p, n, array, 0, n3);
        char[] array2 = new char[n3];
        for (int i = 0; i < n3; ++i) {
            array2[i] = this.H[(n + i) % this.H.length];
        }

        d(array, this.H, 0, n3);
        d(array, array2, 0, n3);
        return new Lr(array, array2);
    }

    public String L() {
        n();
        char[] array = new char[this.N];
        for (int i = 0; i < this.N; ++i) {
            array[i] = p(i);
        }

        String s = new String(array);
        Arrays.fill(array, '\0');
        return s;
    }

    public String J() {
        n();
        return L();
    }

    public CharBuffer X() {
        n();
        CharBuffer allocate = CharBuffer.allocate(this.N);
        for (int i = 0; i < this.N; ++i) {
            allocate.put(i, p(i));
        }

        allocate.flip();
        return allocate.asReadOnlyBuffer();
    }

    public void v() {
        if (!this.y) {
            Arrays.fill(this.p, '\0');
            Arrays.fill(this.H, '\0');
            this.y = true;
        }
    }

    private void n() {
        if (this.y) {
            throw new IllegalStateException("This EncryptedString has been closed and cannot be used");
        }
    }

    public boolean R(Object o) {
        n();
        if (this == o) {
            return true;
        }

        if (!(o instanceof CharSequence sequence)) {
            return false;
        }

        if (this.N != sequence.length()) {
            return false;
        }

        for (int i = 0; i < this.N; ++i) {
            if (p(i) != sequence.charAt(i)) {
                return false;
            }
        }

        return true;
    }

    public int E() {
        n();
        int n = 0;
        for (int i = 0; i < this.N; ++i) {
            n = 31 * n + p(i);
        }
        return n;
    }

    @Override
    public int length() {
        return w();
    }

    @Override
    public char charAt(int index) {
        return p(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return y(start, end);
    }

    @Override
    public String toString() {
        return L();
    }

    @Override
    public void close() {
        v();
    }

    @Override
    public boolean equals(Object obj) {
        return R(obj);
    }

    @Override
    public int hashCode() {
        return E();
    }
}
