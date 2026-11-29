package ru.kalachi.model.loyalty;

public enum Tier {
    BRONZE(5), SILVER(10), GOLD(20);

    private final int percent;
    Tier(int percent) { this.percent = percent; }

    public int getPercent() {
        return percent;
    }
}
