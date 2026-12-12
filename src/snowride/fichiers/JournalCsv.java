package snowride.fichiers;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import snowride.modele.*;

/**
 * Lecture et ecriture de historique.csv, le journal des ouvertures et fermetures (F19).
 * Format : date;gestionnaire;liaison;action, avec une date ISO (2026-11-29T16:30:00)
 * et une action OUVERTURE ou FERMETURE. Chaque action est ajoutee a la fin du fichier.
 */
public class JournalCsv {

    /** Nom du fichier dans le dossier du domaine. */
    public static final String FICHIER = "historique.csv";
    /** En-tete obligatoire du fichier. */
    public static final String ENTETE = "date;gestionnaire;liaison;action";

    private JournalCsv() {
    }

    /**
     * Lit l'historique d'un domaine. Le fichier est facultatif.
     *
     * @param dossier dossier du domaine
     * @param d       domaine deja charge, pour verifier que chaque liaison existe
     * @return l'historique, vide si le fichier n'existe pas
     * @throws IOException si le fichier est mal forme, avec la ligne concernee
     */
    public static Historique lire(Path dossier, DomaineSkiable d) throws IOException {
        Historique h = new Historique();
        Path fichier = dossier.resolve(FICHIER);
        if (!Files.exists(fichier)) {
            return h;
        }
        try (BufferedReader r = Files.newBufferedReader(fichier)) {
            if (!ENTETE.equals(r.readLine())) {
                throw new IOException(fichier + " : en-tete incorrect");
            }
            int numero = 1;
            String ligne;
            while ((ligne = r.readLine()) != null) {
                numero++;
                if (ligne.isBlank()) {
                    continue;
                }
                try {
                    h.ajouter(lireLigne(ligne, d));
                } catch (IllegalArgumentException | DateTimeParseException e) {
                    throw new IOException(fichier + ":" + numero + " : " + e.getMessage(), e);
                }
            }
        }
        return h;
    }

    private static Evenement lireLigne(String ligne, DomaineSkiable d) {
        String[] c = ligne.split(";", -1);
        if (c.length != 4) {
            throw new IllegalArgumentException("Nombre de colonnes incorrect");
        }
        if (!d.estInfrastructure(c[2].strip())) {
            d.liaison(c[2].strip()); // ni liaison ni infrastructure : exception
        }
        boolean ouverture;
        switch (c[3].strip()) {
            case "OUVERTURE" -> ouverture = true;
            case "FERMETURE" -> ouverture = false;
            default -> throw new IllegalArgumentException("Action inconnue : " + c[3]);
        }
        return new Evenement(LocalDateTime.parse(c[0].strip()), c[1].strip(), c[2].strip(), ouverture);
    }

    /**
     * Cree un evenement date de maintenant (a la seconde pres).
     *
     * @param gestionnaire identifiant du gestionnaire
     * @param liaison      identifiant de la liaison
     * @param ouverture    true pour une ouverture
     * @return l'evenement
     */
    public static Evenement maintenant(String gestionnaire, String liaison, boolean ouverture) {
        return new Evenement(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), gestionnaire, liaison, ouverture);
    }

    /**
     * Ajoute un evenement a la fin du fichier ; cree le fichier avec son en-tete s'il n'existe pas.
     *
     * @param dossier dossier du domaine
     * @param e       evenement a enregistrer
     * @throws IOException si l'ecriture echoue
     */
    public static void ajouter(Path dossier, Evenement e) throws IOException {
        Path fichier = dossier.resolve(FICHIER);
        boolean nouveau = !Files.exists(fichier);
        try (BufferedWriter w = Files.newBufferedWriter(fichier,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            if (nouveau) {
                w.write(ENTETE);
                w.newLine();
            }
            w.write(e.date() + ";" + e.gestionnaire() + ";" + e.liaison() + ";"
                    + (e.ouverture() ? "OUVERTURE" : "FERMETURE"));
            w.newLine();
        }
    }
}
