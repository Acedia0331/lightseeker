package dev.acedia.mcsrpractice.seed.profile;

import java.util.*;

/** 段階A専用。開始したスレッドだけ計測し、入れ子は子の時間を引いて二重計上しない。 */
public final class SeedProfile {
    private static final ThreadLocal<State> LOCAL = new ThreadLocal<>();
    private static final Scope OFF = new Scope(null, null, 0L, null);
    private static final class State {
        final long started = System.nanoTime();
        final Map<String, Long> times = new LinkedHashMap<>();
        Scope top;
    }
    public static final class Scope implements AutoCloseable {
        final State state; final String key; final long start; final Scope parent;
        long child;
        Scope(State s, String k, long t, Scope p) { state=s; key=k; start=t; parent=p; }
        public void close() {
            if (state == null) return;
            long elapsed = System.nanoTime()-start;
            state.times.put(key, state.times.getOrDefault(key, 0L)+elapsed-child);
            if (parent != null) parent.child += elapsed;
            state.top=parent;
        }
    }
    public static void start() {
        if (LOCAL.get()!=null) throw new IllegalStateException("計測の二重開始");
        LOCAL.set(new State());
    }
    public static Scope scope(String key) {
        State s=LOCAL.get(); if(s==null) return OFF;
        Scope q=new Scope(s,key,System.nanoTime(),s.top);s.top=q;return q;
    }
    public static void enterChunk() { scope("chunks"); }
    public static void leaveChunk() {
        State s=LOCAL.get(); if(s!=null && s.top!=null && "chunks".equals(s.top.key)) s.top.close();
    }
    public static Map<String, Long> finish() {
        State s=LOCAL.get(); if(s==null) throw new IllegalStateException("計測未開始");
        if(s.top!=null) { LOCAL.remove(); throw new IllegalStateException("計測区間が閉じていません"); }
        long total=System.nanoTime()-s.started, sum=0;
        for(long n:s.times.values()) sum+=n;
        s.times.put("other",total-sum);s.times.put("total",total);LOCAL.remove();return s.times;
    }
    private SeedProfile() {}
}
