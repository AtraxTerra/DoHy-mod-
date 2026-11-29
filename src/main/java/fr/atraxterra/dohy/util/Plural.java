package fr.atraxterra.dohy.util;

/**
 * Un nombre et son nom accorde, a la francaise : « 0 charge », « 1 charge »,
 * « 2 charges ». Remplace les « charge(s) » des menus, qui se lisaient mal.
 */
public final class Plural {

    private Plural() {
    }

    /** « 3 charges » : le pluriel ajoute un s au nom. */
    public static String of(long count, String noun) {
        return count + " " + word(count, noun, noun + "s");
    }

    /** Un pluriel qui ne se fait pas par un s (« 2 pays »), ou un groupe de mots (« 2 pieces deposees »). */
    public static String of(long count, String singular, String plural) {
        return count + " " + word(count, singular, plural);
    }

    /** Le mot seul : le singulier jusqu'a un, le pluriel a partir de deux. */
    public static String word(long count, String singular, String plural) {
        return Math.abs(count) >= 2 ? plural : singular;
    }
}
