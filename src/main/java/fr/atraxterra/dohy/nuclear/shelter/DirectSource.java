package fr.atraxterra.dohy.nuclear.shelter;

/**
 * Un bloc du tag {@code dohy:sources_conteneurs} qui dit lui-meme ce qu'il rayonne, au lieu de la
 * somme de ses cases : le reacteur EPR (son coeur endommage ou fondu, ses assemblages sortis).
 */
public interface DirectSource {

    /** La force de la source, en RAD/s a un bloc de son centre (0 : rien ne sort). */
    double directRads();
}
