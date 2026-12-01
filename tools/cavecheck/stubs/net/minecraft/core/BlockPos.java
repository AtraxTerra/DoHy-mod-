package net.minecraft.core;

public class BlockPos {
    private final int x, y, z;
    public BlockPos(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    public int getX() { return x; }
    public int getY() { return y; }
    public int getZ() { return z; }
    public BlockPos above(int n) { return new BlockPos(x, y + n, z); }
    @Override public String toString() { return "(" + x + "," + y + "," + z + ")"; }
}
