package civbots;

import java.util.Random;

/** Things bots say in chat. Add your own lines here! */
final class Chatter {
    private static final Random RANDOM = new Random();

    private static String pick(String... lines) {
        return lines[RANDOM.nextInt(lines.length)];
    }

    static String hello(String player) {
        return pick("yo " + player, "hey " + player + "!", player + " you're back", "wait " + player + " come here", "hi " + player);
    }

    static String toFriend(String friend) {
        return pick(friend + " got any food?", friend + " we should build a wall", "bro " + friend + " look at this",
                friend + " did you take my stuff??", friend + " want to team up?", friend + " meeting at the village");
    }

    static String work(Bot.Job job) {
        return switch (job) {
            case FIGHTER -> pick("who wants to fight", "training");
            case LUMBERJACK -> pick("getting wood", "this forest is mine");
            case MINER -> pick("mining time", "need more iron");
            case FARMER -> pick("checking the crops", "who stepped on my farm");
            default -> pick("busy", "one sec");
        };
    }

    static String scared() {
        return pick("HELP", "stop hitting me!", "i'm not a fighter!!", "run run run");
    }

    static String heal() {
        return pick("gapple time", "one sec healing", "not today");
    }

    static String died() {
        return pick("NOOO my stuff", "are you serious", "that was lag", "i'll be back");
    }

    static String won(String loser) {
        return pick("gg " + loser, loser + " is down", "too easy", "sorry " + loser);
    }

    static String back() {
        return pick("ok who did that", "i'm back", "revenge time");
    }

    static String idle() {
        return pick("this village is getting big", "anyone want to trade?", "i heard something...", "brb", "what a nice day");
    }
}
