package com.blockshow;

/** goal: тики для временных, штуки для остальных. 20 тиков = 1 секунда. */
public enum Challenge {
    CIRCLE("Неделя в круге", "7 игровых дней не выходи из круга", 168000, 1000000, true),
    NO_DAMAGE("Неприкасаемый", "10 минут без урона", 12000, 100000, true),
    NO_JUMP("Ноги на земле", "5 минут без прыжков", 6000, 50000, true),
    SURVIVE("Одна жизнь", "3 игровых дня без смерти", 72000, 250000, true),
    ZOMBIES("Охотник", "Победи 20 зомби", 20, 75000, false),
    LOGS("Лесоруб", "Собери 64 дубовых бревна", 64, 30000, false),
    DIAMONDS("Алмазная лихорадка", "Собери 10 алмазов", 10, 200000, false),
    SKY("До небес", "Поднимись на высоту 200", 200, 60000, false);

    public final String title, text;
    public final int goal, reward;
    public final boolean timed;

    Challenge(String title, String text, int goal, int reward, boolean timed) {
        this.title = title;
        this.text = text;
        this.goal = goal;
        this.reward = reward;
        this.timed = timed;
    }
}
