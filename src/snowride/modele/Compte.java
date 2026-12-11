package snowride.modele;

/**
 * Compte d'un gestionnaire du domaine.
 * La sécurité n'est pas l'objet du projet : le mot de passe est lu en clair
 * dans un fichier (hypothèse Q10 du rendu 1).
 *
 * @param identifiant identifiant de connexion, unique
 * @param motDePasse  mot de passe associé
 */
public record Compte(String identifiant, String motDePasse) {

    /**
     * Vérifie que l'identifiant et le mot de passe ne sont pas vides.
     *
     * @throws IllegalArgumentException si un champ est vide
     */
    public Compte {
        if (identifiant.isBlank() || motDePasse.isBlank()) {
            throw new IllegalArgumentException("Compte sans identifiant ou mot de passe");
        }
    }

    /**
     * Indique si les informations saisies correspondent à ce compte.
     *
     * @param id  identifiant saisi
     * @param mdp mot de passe saisi
     * @return true si les deux correspondent
     */
    public boolean correspond(String id, String mdp) {
        return identifiant.equals(id) && motDePasse.equals(mdp);
    }
}
