package snowride;

import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.GraphicsEnvironment;
import snowride.controleur.Console;
import snowride.vue.FenetreSnowRide;

/** Point d'entree de l'application SnowRide. */
public class Main {

    // domaine utilise si aucun dossier n'est donne en argument
    private static final String DOMAINE_PAR_DEFAUT = "data/exemples/station";

    private Main() {
    }

    /**
     * Lance l'application : fenetre graphique par defaut, console avec l'option --console
     * (ou automatiquement si aucun ecran n'est disponible).
     *
     * @param args [--console] [dossier du domaine] (data/exemples/station par defaut)
     */
    public static void main(String[] args) {
        boolean console = false;
        String dossier = DOMAINE_PAR_DEFAUT;
        int dossiers = 0;
        for (String a : args) {
            if (a.equals("--console")) {
                console = true;
            } else {
                dossier = a;
                dossiers++;
            }
        }
        if (dossiers > 1) {
            System.out.println("Usage : java -jar SnowRide.jar [--console] [dossier du domaine]");
            return;
        }
        if (!Files.isDirectory(Path.of(dossier))) {
            System.out.println("Dossier introuvable : " + Path.of(dossier).toAbsolutePath());
            System.out.println("Le programme doit etre lance depuis le dossier SnowRide_Code_Java.");
            return;
        }
        if (console || GraphicsEnvironment.isHeadless()) {
            new Console().lancer(dossier);
        } else {
            FenetreSnowRide.ouvrir(Path.of(dossier));
        }
    }
}
