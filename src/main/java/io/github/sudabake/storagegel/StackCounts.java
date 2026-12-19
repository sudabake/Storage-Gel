package io.github.sudabake.storagegel;

final class StackCounts {
    private StackCounts() {}
    static long stacks(long n,int max) { return n==0 ? 0 : 1+(n-1)/max; }
}
