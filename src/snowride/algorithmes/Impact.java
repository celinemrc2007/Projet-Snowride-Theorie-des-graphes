package snowride.algorithmes;

import java.util.Set;
import snowride.modele.Point;

/**
 * Consequences d'une fermeture sur l'accessibilite.
 *
 * @param inaccessibles points qu'on ne peut plus atteindre depuis une entree
 * @param sansRetour    points encore atteignables mais d'ou l'on ne peut plus revenir a une entree
 */
public record Impact(Set<Point> inaccessibles, Set<Point> sansRetour) {
}
