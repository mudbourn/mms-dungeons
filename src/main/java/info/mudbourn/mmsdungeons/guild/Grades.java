package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.expedition.Difficulties;
import java.util.List;

public final class Grades {

    private Grades() {
    }

    static int renown(Guild guild) {
        long total = 0L;

        for (GuildClear clear : guild.clears) {
            int points = switch (Difficulties.ORDER.indexOf(clear.difficulty())) {
                case 0 -> 1;
                case 1 -> 2;
                case 2 -> 4;
                case 3 -> 8;
                case 4 -> 16;
                default -> 0;
            };

            total += (long) points * clear.count();
        }

        return (int) Math.min(
            Integer.MAX_VALUE,
            total
        );
    }

    public static int of(Guild guild) {
        List<GuildsConfig.Grade> grades = GuildsConfig.get().grades;
        int renown = renown(guild);
        int grade = 1;

        for (int i = 1; i < grades.size(); i++) {
            GuildsConfig.Grade next = grades.get(i);

            if (renown >= next.renown && hasCleared(
                guild,
                next.clear
            )) {
                grade = i + 1;
            }
        }

        return grade;
    }

    static int claims(Guild guild) {
        return guild.isPublic ? GuildsConfig.get().guildClaims : row(guild).claims;
    }

    static int bounties(Guild guild) {
        return guild.isPublic ? GuildsConfig.get().bountiesPerGuild : row(guild).bounties;
    }

    static String next(Guild guild) {
        List<GuildsConfig.Grade> grades = GuildsConfig.get().grades;
        int grade = of(guild);

        if (grade >= grades.size()) {
            return "";
        }

        GuildsConfig.Grade next = grades.get(grade);
        String text = "Grade " + (grade + 1) + " needs " + next.renown + " renown (now " + renown(guild) + ")";

        if (!hasCleared(
            guild,
            next.clear
        )) {
            text += " and a clear of " + Difficulties.tier(next.clear).name() + " tier or higher";
        }

        return text + ".";
    }

    private static GuildsConfig.Grade row(Guild guild) {
        return GuildsConfig.get().grades.get(of(guild) - 1);
    }

    private static boolean hasCleared(
        Guild guild,
        String difficulty
    ) {
        if (difficulty.isEmpty()) {
            return true;
        }

        return guild.clears.stream().anyMatch(clear -> Difficulties.atLeast(
            clear.difficulty(),
            difficulty
        ));
    }
}
