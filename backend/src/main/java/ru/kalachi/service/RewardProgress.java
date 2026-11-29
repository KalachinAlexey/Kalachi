package ru.kalachi.service;

record RewardProgress(long qualifying, long consumed) {
    long availableDrinks() { return Math.max(0, qualifying - 5 * consumed); }
    boolean rewardAvailable() { return availableDrinks() >= 5; }
}
