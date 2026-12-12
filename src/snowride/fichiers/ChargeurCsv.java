package snowride.fichiers;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import snowride.modele.*;
import snowride.algorithmes.Demande;

/**
 * Lit un domaine depuis un dossier : points.csv, liaisons.csv et, si present, demande.csv.
 * Fichiers UTF-8, separateur point-virgule, en-tete obligatoire, pas de guillemets.
 */
public class ChargeurCsv {

    /** En-tete obligatoire de points.csv. */
    public static final String ENTETE_POINTS = "id;nom;altitude;type";
    /** En-tete obligatoire de liaisons.csv. */
    public static final String ENTETE_LIAISONS = "id;depart;arrivee;longueur;ouverte;nature;type;niveau;neige;vitesse;attente;debit";
    /** En-tete obligatoire de demande.csv. */
    public static final String ENTETE_DEMANDE = "origine;destination;skieurs_h";
    /** En-tete obligatoire du fichier des comptes gestionnaires. */
    public static final String ENTETE_COMPTES = "identifiant;mot_de_passe";

    private ChargeurCsv() {
    }

    /**
     * Construit un domaine a partir de points.csv et liaisons.csv.
     * Toute donnee invalide fait echouer le chargement avec le fichier et la ligne concernes.
     *
     * @param dossier dossier du domaine
     * @return le domaine charge
     * @throws IOException si un fichier est absent, mal forme ou incoherent
     */
    public static DomaineSkiable charger(Path dossier) throws IOException {
        DomaineSkiable d = new DomaineSkiable();
        lire(dossier.resolve("points.csv"), ENTETE_POINTS, c -> d.ajouter(lirePoint(c)));
        lire(dossier.resolve("liaisons.csv"), ENTETE_LIAISONS, c -> d.ajouter(lireLiaison(c, d)));
        if (d.entrees().isEmpty()) {
            throw new IOException(dossier + " : aucun bas de station ni parking");
        }
        return d;
    }

    /**
     * Lit la demande de pointe. Le fichier est facultatif.
     *
     * @param dossier dossier du domaine
     * @param d       domaine deja charge, pour retrouver les points
     * @return les demandes, ou une liste vide si demande.csv n'existe pas
     * @throws IOException si le fichier est mal forme ou cite un point inconnu
     */
    public static List<Demande> chargerDemande(Path dossier, DomaineSkiable d) throws IOException {
        List<Demande> demandes = new ArrayList<>();
        Path fichier = dossier.resolve("demande.csv");
        if (Files.exists(fichier)) {
            lire(fichier, ENTETE_DEMANDE, c -> demandes.add(
                    new Demande(d.point(c[0]), d.point(c[1]), Double.parseDouble(c[2]))));
        }
        return demandes;
    }

    /**
     * Lit les comptes des gestionnaires. Un identifiant ne peut apparaitre qu'une fois.
     *
     * @param fichier chemin du fichier des comptes
     * @return la liste des comptes
     * @throws IOException si le fichier est absent, mal forme ou contient un doublon
     */
    public static List<Compte> chargerComptes(Path fichier) throws IOException {
        List<Compte> comptes = new ArrayList<>();
        lire(fichier, ENTETE_COMPTES, c -> {
            for (Compte existant : comptes) {
                if (existant.identifiant().equals(c[0])) {
                    throw new IllegalArgumentException("Compte en double : " + c[0]);
                }
            }
            comptes.add(new Compte(c[0], c[1]));
        });
        return comptes;
    }


    /**
     * Ajoute un nouveau compte gestionnaire dans le fichier CSV et verifie l'unicite de l'identifiant.
     *
     * @param fichier          chemin du fichier des comptes
     * @param comptesExistants liste des comptes deja en memoire
     * @param identifiant      nouvel identifiant
     * @param motDePasse       nouveau mot de passe
     * @return le compte cree
     * @throws IOException si l'ecriture sur le disque echoue
     */
    public static Compte ajouterCompte(Path fichier, List<Compte> comptesExistants, String identifiant, String motDePasse)
            throws IOException {
        String id = identifiant == null ? "" : identifiant.strip();
        String mdp = motDePasse == null ? "" : motDePasse.strip();
        if (id.isEmpty() || mdp.isEmpty()) {
            throw new IllegalArgumentException("L'identifiant et le mot de passe ne peuvent pas etre vides.");
        }
        if (id.contains(";") || mdp.contains(";")) {
            throw new IllegalArgumentException("Le caractere ';' est interdit.");
        }
        for (Compte existant : comptesExistants) {
            if (existant.identifiant().equalsIgnoreCase(id)) {
                throw new IllegalArgumentException("Cet identifiant existe deja : " + id);
            }
        }
        Compte nouveau = new Compte(id, mdp);
        if (!Files.exists(fichier)) {
            if (fichier.getParent() != null) {
                Files.createDirectories(fichier.getParent());
            }
            Files.writeString(fichier, ENTETE_COMPTES + "\n" + id + ";" + mdp + "\n", StandardCharsets.UTF_8);
        } else {
            String contenu = Files.readString(fichier, StandardCharsets.UTF_8);
            String prefixe = contenu.endsWith("\n") || contenu.isEmpty() ? "" : "\n";
            Files.writeString(fichier, prefixe + id + ";" + mdp + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        }
        return nouveau;
    }

    private static Point lirePoint(String[] c) {
        return new Point(c[0], c[1], Integer.parseInt(c[2]), TypePoint.valueOf(c[3]));
    }

    private static Liaison lireLiaison(String[] c, DomaineSkiable d) {
        String id = c[0];
        Point depart = d.point(c[1]);
        Point arrivee = d.point(c[2]);
        int longueur = Integer.parseInt(c[3]);
        boolean ouverte = lireBooleen(c[4]);

        if (c[5].equals("PISTE")) {
            verifierVides(c[9], c[10], c[11]); // vitesse, attente et debit ne concernent pas une piste
            return new Piste(id, depart, arrivee, longueur, ouverte,
                    Niveau.valueOf(c[7]), TypePiste.valueOf(c[6]), Neige.valueOf(c[8]));
        }
        if (c[5].equals("REMONTEE")) {
            verifierVides(c[7], c[8]); // niveau et neige ne concernent pas une remontee
            return new Remontee(id, depart, arrivee, longueur, ouverte, TypeRemontee.valueOf(c[6]),
                    Double.parseDouble(c[9]), Double.parseDouble(c[10]), Integer.parseInt(c[11]));
        }
        throw new IllegalArgumentException("Nature inconnue : " + c[5]);
    }

    // Lit chaque ligne et indique le fichier et la ligne en cas d'erreur
    private static void lire(Path fichier, String entete, Consumer<String[]> traiterLigne) throws IOException {
        try (BufferedReader r = Files.newBufferedReader(fichier)) {
            if (!entete.equals(r.readLine())) {
                throw new IOException(fichier + " : en-tete incorrect");
            }
            int nbColonnes = entete.split(";").length;
            int numero = 1;
            String ligne;
            while ((ligne = r.readLine()) != null) {
                numero++;
                if (ligne.isBlank()) {
                    continue;
                }
                try {
                    String[] colonnes = ligne.split(";", -1);
                    if (colonnes.length != nbColonnes) {
                        throw new IllegalArgumentException("Nombre de colonnes incorrect");
                    }
                    for (int i = 0; i < colonnes.length; i++) {
                        colonnes[i] = colonnes[i].strip();
                    }
                    traiterLigne.accept(colonnes);
                } catch (IllegalArgumentException e) {
                    throw new IOException(fichier + ":" + numero + " : " + e.getMessage(), e);
                }
            }
        }
    }

    private static boolean lireBooleen(String s) {
        if (s.equals("true")) {
            return true;
        }
        if (s.equals("false")) {
            return false;
        }
        throw new IllegalArgumentException("Booleen attendu : " + s);
    }

    private static void verifierVides(String... champs) {
        for (String champ : champs) {
            if (!champ.isEmpty()) {
                throw new IllegalArgumentException("Champs non applicables a laisser vides");
            }
        }
    }
}
