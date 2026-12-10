package androidx.core.util;

/** Minimaler Ersatz fuer androidx.core.util.Pair (nur das, was androidx.webkit braucht). */
public class Pair<F, S> {
    public final F first;
    public final S second;

    public Pair(F first, S second) { this.first = first; this.second = second; }

    public static <A, B> Pair<A, B> create(A a, B b) { return new Pair<>(a, b); }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Pair)) return false;
        Pair<?, ?> p = (Pair<?, ?>) o;
        return java.util.Objects.equals(p.first, first) && java.util.Objects.equals(p.second, second);
    }

    @Override public int hashCode() { return java.util.Objects.hashCode(first) ^ java.util.Objects.hashCode(second); }
}
