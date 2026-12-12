package snowride.vue;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import snowride.algorithmes.*;
import snowride.controleur.ControleurGraphique;
import snowride.modele.*;
import snowride.modele.Point;

/**
 * Interface graphique de SnowRide (Swing). A gauche la carte du domaine, a droite les fonctions
 * reparties en onglets, en bas les resultats. Les textes de resultat sont produits par
 * {@link VueConsole} : la console et la fenetre affichent donc exactement la meme chose.
 */
public class FenetreSnowRide extends JFrame {

    private static final Color VIOLET = new Color(0x2d1b69);
    private static final Color VIOLET_CLAIR = new Color(0x5b2be0);
    private static final Font POLICE_RESULTAT = new Font(Font.MONOSPACED, Font.PLAIN, 12);

    private final ControleurGraphique controleur;
    private final CarteDomaine carte = new CarteDomaine();
    private final JTextArea resultats = new JTextArea(9, 60);
    private final JLabel resume = new JLabel();
    private final JLabel session = new JLabel();
    private final JButton boutonSession = new JButton();
    private final JComboBox<String> choixDomaine = new JComboBox<>();
    private final JTabbedPane onglets = new JTabbedPane();

    // listes de points et de liaisons, mises a jour a chaque chargement
    // pour chaque liste de points : true si la valeur par defaut est le point le plus bas
    private final Map<JComboBox<String>, Boolean> listesPoints = new LinkedHashMap<>();
    private final List<JComboBox<String>> listesRemontees = new ArrayList<>();
    private final JComboBox<String> listeInfrastructures = new JComboBox<>();
    private final DefaultTableModel modeleLiaisons = new DefaultTableModel(
            new String[] {"Id", "Nature", "De", "Vers", "Type", "Niveau", "Longueur", "Duree", "Etat"}, 0) {
        @Override
        public boolean isCellEditable(int ligne, int colonne) {
            return false;
        }
    };
    private final JTable tableLiaisons = new JTable(modeleLiaisons);
    private final DefaultTableModel modeleCapacite = new DefaultTableModel(
            new String[] {"Remontee", "Type", "Capacite", "Charge", "Taux", "Temps", "Etat", "Goulot structurel"}, 0) {
        @Override
        public boolean isCellEditable(int ligne, int colonne) {
            return false;
        }
    };
    private final List<JComponent> boutonsGestionnaire = new ArrayList<>();

    private static final int ONGLET_GESTION = 2;
    private static final int ONGLET_CAPACITE = 3;

    /**
     * Construit la fenetre et charge le domaine donne.
     *
     * @param controleur controleur de l'application
     * @param dossier    domaine a charger au demarrage
     */
    public FenetreSnowRide(ControleurGraphique controleur, Path dossier) {
        super("SnowRide - domaine skiable");
        this.controleur = controleur;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        add(barreDuHaut(), BorderLayout.NORTH);

        onglets.addTab("Itineraire", ongletItineraire());
        onglets.addTab("Glisse", ongletGlisse());
        onglets.addTab("Gestion", ongletGestion());
        onglets.addTab("Capacite", ongletCapacite());

        resultats.setEditable(false);
        resultats.setFont(POLICE_RESULTAT);
        resultats.setMargin(new Insets(6, 8, 6, 8));
        JScrollPane defilement = new JScrollPane(resultats);
        defilement.setBorder(BorderFactory.createTitledBorder("Resultats"));

        carte.setMinimumSize(new Dimension(320, 400));
        carte.setPreferredSize(new Dimension(540, 720));

        JPanel droite = new JPanel(new BorderLayout());
        droite.add(onglets, BorderLayout.CENTER);
        droite.add(defilement, BorderLayout.SOUTH);
        droite.setMinimumSize(new Dimension(480, 400));
        droite.setPreferredSize(new Dimension(792, 700));

        JSplitPane separation = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, carte, droite);
        separation.setResizeWeight(0.40);
        separation.setDividerLocation(0.40);
        separation.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                separation.setDividerLocation(0.40);
            }
        });
        add(separation, BorderLayout.CENTER);

        mettreAJourSession();
        charger(dossier);
        pack();
        setSize(1320, 820);
        separation.setDividerLocation(0.40);
        setLocationRelativeTo(null);
    }

    // ---------------------------------------------------------------------
    // Construction de l'interface
    // ---------------------------------------------------------------------

    private JComponent barreDuHaut() {
        JPanel barre = new JPanel(new BorderLayout());
        barre.setBackground(VIOLET);
        barre.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JLabel titre = new JLabel("SnowRide");
        titre.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        titre.setForeground(Color.WHITE);

        JPanel gauche = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        gauche.setOpaque(false);
        gauche.add(titre);
        JLabel etiquette = new JLabel("Domaine :");
        etiquette.setForeground(Color.WHITE);
        gauche.add(etiquette);
        for (String nom : controleur.domainesDisponibles()) {
            choixDomaine.addItem(nom);
        }
        gauche.add(choixDomaine);
        choixDomaine.addActionListener(e -> {
            if (choixDomaine.isFocusOwner() && choixDomaine.getSelectedItem() != null) {
                charger(ControleurGraphique.DOSSIER_EXEMPLES.resolve((String) choixDomaine.getSelectedItem()));
            }
        });
        JButton charger = new JButton("Charger");
        charger.addActionListener(e -> charger(ControleurGraphique.DOSSIER_EXEMPLES.resolve((String) choixDomaine.getSelectedItem())));
        gauche.add(charger);
        resume.setForeground(new Color(0xd9cef8));
        gauche.add(resume);

        JPanel droite = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        droite.setOpaque(false);
        session.setForeground(Color.WHITE);
        droite.add(session);
        boutonSession.addActionListener(e -> basculerSession());
        droite.add(boutonSession);

        barre.add(gauche, BorderLayout.WEST);
        barre.add(droite, BorderLayout.EAST);
        return barre;
    }

    private JComboBox<String> listePoints(boolean enBas) {
        JComboBox<String> liste = new JComboBox<>();
        listesPoints.put(liste, enBas);
        return liste;
    }

    private JComboBox<String> listeRemontees() {
        JComboBox<String> liste = new JComboBox<>();
        listesRemontees.add(liste);
        return liste;
    }

    // grille "libelle : champ" reutilisee par tous les onglets
    private static JPanel formulaire(Object... libellesEtChamps) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < libellesEtChamps.length; i += 2) {
            c.gridy = i / 2;
            c.gridx = 0;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            p.add(new JLabel((String) libellesEtChamps[i]), c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            p.add((Component) libellesEtChamps[i + 1], c);
        }
        return p;
    }

    private static JPanel ligneBoutons(JComponent... boutons) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        for (JComponent b : boutons) {
            p.add(b);
        }
        return p;
    }

    private static <E extends Enum<E>> JPanel casesExclusion(Class<E> type, Set<E> ignorer, Map<E, JCheckBox> cases) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        for (E e : type.getEnumConstants()) {
            if (ignorer.contains(e)) {
                continue;
            }
            JCheckBox c = new JCheckBox(e.name().toLowerCase(Locale.ROOT).replace('_', ' '));
            cases.put(e, c);
            p.add(c);
        }
        return p;
    }

    private static <E extends Enum<E>> Set<E> cochees(Class<E> type, Map<E, JCheckBox> cases) {
        Set<E> resultat = EnumSet.noneOf(type);
        for (Map.Entry<E, JCheckBox> e : cases.entrySet()) {
            if (e.getValue().isSelected()) {
                resultat.add(e.getKey());
            }
        }
        return resultat;
    }

    private JComponent ongletItineraire() {
        JComboBox<String> depart = listePoints(true);
        JComboBox<String> arrivee = listePoints(false);
        JComboBox<Niveau> niveau = new JComboBox<>(Niveau.values());
        niveau.setSelectedItem(Niveau.NOIR);
        JComboBox<Critere> critere = new JComboBox<>(Critere.values());
        Map<TypePiste, JCheckBox> pistes = new EnumMap<>(TypePiste.class);
        Map<TypeRemontee, JCheckBox> remontees = new EnumMap<>(TypeRemontee.class);

        JButton chercher = new JButton("Chercher l'itineraire");
        chercher.addActionListener(e -> executer(() -> {
            Criteres c = new Criteres((Niveau) niveau.getSelectedItem(), cochees(TypePiste.class, pistes),
                    cochees(TypeRemontee.class, remontees), (Critere) critere.getSelectedItem());
            Optional<Itineraire> i = controleur.itineraire(id(depart), id(arrivee), c);
            afficherItineraire(i);
        }));
        JButton compromis = new JButton("Compromis (F15)");
        compromis.addActionListener(e -> executer(() -> {
            Criteres c = new Criteres((Niveau) niveau.getSelectedItem(), cochees(TypePiste.class, pistes),
                    cochees(TypeRemontee.class, remontees), Critere.DUREE);
            List<Compromis> liste = controleur.compromis(id(depart), id(arrivee), c);
            ecrire(v -> v.compromis(liste));
            carte.effacerMarques();
            if (!liste.isEmpty()) {
                carte.surligner(liste.get(0).itineraire().arcs());
            }
        }));
        JPanel p = formulaire(
                "Depart", depart,
                "Arrivee", arrivee,
                "Niveau maximal", niveau,
                "Optimiser", critere,
                "Exclure les pistes", casesExclusion(TypePiste.class, Set.of(TypePiste.NORMALE), pistes),
                "Exclure les remontees", casesExclusion(TypeRemontee.class, Set.of(), remontees),
                "", ligneBoutons(chercher, compromis));
        return enHaut(p);
    }

    private JComponent ongletGlisse() {
        JComboBox<String> depart = listePoints(true);
        JSpinner descentes = new JSpinner(new SpinnerNumberModel(2, 1, 100, 1));
        JComboBox<Niveau> niveau = new JComboBox<>(Niveau.values());
        niveau.setSelectedItem(Niveau.NOIR);
        JCheckBox retour = new JCheckBox("revenir au point de depart", true);
        JSpinner minutes = new JSpinner(new SpinnerNumberModel(30, 5, 480, 5));
        JRadioButton parDescentes = new JRadioButton("un nombre de descentes, le plus vite possible", true);
        JRadioButton parDuree = new JRadioButton("une duree maximale, le plus de pistes possible");
        ButtonGroup groupe = new ButtonGroup();
        groupe.add(parDescentes);
        groupe.add(parDuree);
        JPanel modes = new JPanel(new GridLayout(2, 1));
        modes.add(parDescentes);
        modes.add(parDuree);
        JButton chercher = new JButton("Proposer un parcours");
        chercher.addActionListener(e -> executer(() -> {
            Criteres c = new Criteres((Niveau) niveau.getSelectedItem(), Set.of(), Set.of(), Critere.DUREE);
            if (parDescentes.isSelected()) {
                afficherItineraire(controleur.glisse(id(depart), (Integer) descentes.getValue(), retour.isSelected(), c));
            } else {
                double budget = ((Number) minutes.getValue()).doubleValue();
                Optional<Itineraire> i = controleur.glisseDuree(id(depart), budget, retour.isSelected(), c);
                ecrire(v -> v.glisseDuree(i, budget));
                carte.effacerMarques();
                i.ifPresent(it -> carte.surligner(it.arcs()));
            }
        }));
        return enHaut(formulaire(
                "Depart", depart,
                "Rechercher selon", modes,
                "Nombre de descentes", descentes,
                "Duree maximale (min)", minutes,
                "Niveau maximal", niveau,
                "Retour", retour,
                "", ligneBoutons(chercher)));
    }

    private JComponent ongletGestion() {
        tableLiaisons.setRowHeight(22);
        tableLiaisons.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tableLiaisons.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object valeur, boolean choisi, boolean focus, int l, int c) {
                Component comp = super.getTableCellRendererComponent(t, valeur, choisi, focus, l, c);
                if (!choisi) {
                    boolean fermee = "fermee".equals(t.getValueAt(l, 8));
                    comp.setForeground(fermee ? new Color(0xc92a2a) : Color.BLACK);
                }
                return comp;
            }
        });

        JButton fermer = new JButton("Fermer");
        fermer.addActionListener(e -> executer(() -> changerEtat(false)));
        JButton ouvrir = new JButton("Ouvrir");
        ouvrir.addActionListener(e -> executer(() -> changerEtat(true)));
        JButton impact = new JButton("Simuler la fermeture");
        impact.addActionListener(e -> executer(() -> {
            String id = liaisonChoisie();
            Impact i = controleur.impact(id);
            ecrire(v -> {
                v.message("Simulation de la fermeture de " + id + " (le domaine n'est pas modifie) :");
                v.impact(i);
            });
            carte.effacerMarques();
            carte.marquerImpact(i.inaccessibles(), i.sansRetour());
        }));
        JButton critiques = new JButton("Liaisons critiques");
        critiques.addActionListener(e -> executer(() -> {
            Map<String, Impact> liste = controleur.critiques();
            ecrire(v -> {
                if (liste.isEmpty()) {
                    v.message("Aucune liaison critique.");
                }
                for (Map.Entry<String, Impact> c : liste.entrySet()) {
                    v.message(c.getKey());
                    v.impact(c.getValue());
                }
            });
        }));
        JButton historique = new JButton("Historique (F19)");
        historique.addActionListener(e -> executer(() -> {
            List<Evenement> evenements = controleur.historique();
            ecrire(v -> v.historique(evenements));
        }));
        boutonsGestionnaire.addAll(List.of(fermer, ouvrir, impact, critiques, historique));

        // infrastructures : restaurants, salles hors-sac, sanitaires
        JComboBox<String> infra = listeInfrastructures;
        JButton voirInfra = new JButton("Infrastructures");
        voirInfra.addActionListener(e -> ecrire(v -> v.infrastructures(controleur.domaine())));
        JButton fermerInfra = new JButton("Fermer");
        fermerInfra.addActionListener(e -> executer(() -> changerInfrastructure(id(infra), false)));
        JButton ouvrirInfra = new JButton("Ouvrir");
        ouvrirInfra.addActionListener(e -> executer(() -> changerInfrastructure(id(infra), true)));
        boutonsGestionnaire.addAll(List.of(fermerInfra, ouvrirInfra));
        JPanel infrastructures = ligneBoutons(new JLabel("Infrastructure :"), infra, fermerInfra, ouvrirInfra, voirInfra);

        JPanel bas = new JPanel(new GridLayout(2, 1));
        bas.add(ligneBoutons(fermer, ouvrir, impact, critiques, historique));
        bas.add(infrastructures);
        JPanel p = new JPanel(new BorderLayout());
        p.add(new JScrollPane(tableLiaisons), BorderLayout.CENTER);
        p.add(bas, BorderLayout.SOUTH);
        return p;
    }

    private JComponent ongletCapacite() {
        JTable table = new JTable(modeleCapacite);
        table.setRowHeight(22);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object valeur, boolean choisi, boolean focus, int l, int c) {
                Component comp = super.getTableCellRendererComponent(t, valeur, choisi, focus, l, c);
                if (!choisi) {
                    Object etat = t.getValueAt(l, 6);
                    Color fond = Color.WHITE;
                    if ("SATUREE".equals(etat)) {
                        fond = new Color(0xffc9c9);
                    } else if ("TENDUE".equals(etat)) {
                        fond = new Color(0xffe8cc);
                    }
                    comp.setBackground(fond);
                }
                return comp;
            }
        });

        JButton analyser = new JButton("Analyser la situation");
        analyser.addActionListener(e -> executer(() -> afficherBilan(controleur.bilan(Scenario.ACTUEL), null)));

        JComboBox<String> action = new JComboBox<>(new String[] {"augmenter", "remplacer", "doubler"});
        JComboBox<String> remontee = listeRemontees();
        JSpinner facteur = new JSpinner(new SpinnerNumberModel(1.5, 1.1, 5.0, 0.1));
        JComboBox<TypeRemontee> type = new JComboBox<>(TypeRemontee.values());
        type.setSelectedItem(TypeRemontee.TELECABINE);
        JButton tester = new JButton("Tester le scenario");
        tester.addActionListener(e -> executer(() -> {
            Scenario s = controleur.scenario((String) action.getSelectedItem(), id(remontee),
                    ((Number) facteur.getValue()).doubleValue(), (TypeRemontee) type.getSelectedItem());
            afficherBilan(controleur.bilan(s), controleur.bilan(Scenario.ACTUEL));
        }));
        JButton strategies = new JButton("Comparer les strategies");
        strategies.addActionListener(e -> executer(() -> {
            Bilan actuel = controleur.bilan(Scenario.ACTUEL);
            List<Bilan> liste = controleur.strategies();
            ecrire(v -> v.strategies(actuel, liste));
        }));

        JComboBox<String> source = listePoints(true);
        JComboBox<String> puits = listePoints(false);
        JButton flot = new JButton("Debit maximal");
        flot.addActionListener(e -> executer(() -> {
            Flot f = controleur.flot(id(source), id(puits));
            Point s = controleur.domaine().point(id(source));
            Point t = controleur.domaine().point(id(puits));
            ecrire(v -> v.flot(s, t, f));
            carte.effacerMarques();
            carte.surligner(new ArrayList<Liaison>(f.coupe()));
        }));
        JButton criticite = new JButton("Criticite de debit");
        criticite.addActionListener(e -> executer(() -> {
            Map<Remontee, Double> pertes = controleur.criticiteDebit();
            ecrire(v -> v.criticiteDebit(pertes));
        }));
        boutonsGestionnaire.addAll(List.of(analyser, tester, strategies, flot, criticite));

        JPanel scenario = formulaire(
                "Action", action,
                "Remontee", remontee,
                "Facteur (augmenter)", facteur,
                "Nouveau type (remplacer)", type,
                "", ligneBoutons(tester, strategies));
        scenario.setBorder(BorderFactory.createTitledBorder("Strategies d'amelioration"));
        JPanel flots = formulaire("Depart", source, "Arrivee", puits, "", ligneBoutons(flot, criticite));
        flots.setBorder(BorderFactory.createTitledBorder("Flot maximal"));

        JPanel bas = new JPanel(new GridLayout(1, 2));
        bas.add(scenario);
        bas.add(flots);

        JPanel p = new JPanel(new BorderLayout());
        p.add(ligneBoutons(analyser), BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        p.add(bas, BorderLayout.SOUTH);
        return p;
    }

    private static JComponent enHaut(JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.add(c, BorderLayout.NORTH);
        return p;
    }

    // ---------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------

    private void charger(Path dossier) {
        try {
            String avertissement = controleur.charger(dossier);
            String nomDomaine = dossier.getFileName().toString();
            remplirListes();
            carte.afficher(controleur.domaine(), nomDomaine);
            choixDomaine.setSelectedItem(nomDomaine);
            DomaineSkiable d = controleur.domaine();
            long nbPistes = d.liaisons().stream().filter(a -> a instanceof Piste).count();
            long nbRemontees = d.liaisons().stream().filter(a -> a instanceof Remontee).count();
            resume.setText(String.format("(%d pts - %d pistes - %d rem.)", d.points().size(), nbPistes, nbRemontees));
            setTitle("SnowRide - Domaine actif : " + nomDomaine.toUpperCase(Locale.ROOT));
            onglets.setSelectedIndex(0);
            if (carte.getParent() instanceof JSplitPane sp && sp.getWidth() > 0) {
                sp.setDividerLocation(0.40);
            }
            ecrire(v -> {
                v.message("=== NOUVEAU DOMAINE CHARGE : " + nomDomaine.toUpperCase(Locale.ROOT) + " ===");
                v.resumeDomaine(dossier.toString(), d);
                if (!avertissement.isEmpty()) {
                    v.message(avertissement);
                }
            });
        } catch (IOException e) {
            erreur("Chargement impossible : " + e.getMessage());
        }
    }

    private void remplirListes() {
        DomaineSkiable d = controleur.domaine();
        List<Point> points = new ArrayList<>(d.points());
        points.sort(Comparator.comparingInt(Point::altitude).reversed());
        for (Map.Entry<JComboBox<String>, Boolean> e : listesPoints.entrySet()) {
            JComboBox<String> liste = e.getKey();
            liste.removeAllItems();
            for (Point p : points) {
                liste.addItem(p.id() + " - " + p.nom() + " (" + p.altitude() + " m)");
            }
            // valeur par defaut : depart en bas, arrivee en haut
            if (liste.getItemCount() > 0) {
                liste.setSelectedIndex(e.getValue() ? liste.getItemCount() - 1 : 0);
            }
        }
        for (JComboBox<String> liste : listesRemontees) {
            liste.removeAllItems();
            for (Liaison a : d.liaisons()) {
                if (a instanceof Remontee r) {
                    liste.addItem(r.id + " - " + r.type + " (" + r.debit + " skieurs/h)");
                }
            }
        }
        remplirInfrastructures();
        remplirTableLiaisons();
        modeleCapacite.setRowCount(0);
    }

    private void remplirInfrastructures() {
        DomaineSkiable d = controleur.domaine();
        int choix = Math.max(0, listeInfrastructures.getSelectedIndex());
        listeInfrastructures.removeAllItems();
        for (Point p : d.infrastructures()) {
            listeInfrastructures.addItem(p.id() + " - " + p.nom() + (d.infrastructureOuverte(p) ? "" : " (fermee)"));
        }
        if (choix < listeInfrastructures.getItemCount()) {
            listeInfrastructures.setSelectedIndex(choix);
        }
    }

    private void changerInfrastructure(String id, boolean ouvrir) throws IOException {
        controleur.changerEtatInfrastructure(id, ouvrir);
        remplirInfrastructures();
        carte.repaint();
        ecrire(v -> {
            v.message(id + " " + (ouvrir ? "ouverte" : "fermee") + " par " + controleur.gestionnaire() + ".");
            v.infrastructures(controleur.domaine());
        });
    }

    private void remplirTableLiaisons() {
        modeleLiaisons.setRowCount(0);
        for (Liaison a : controleur.domaine().liaisons()) {
            String nature = (a instanceof Piste) ? "piste" : "remontee";
            String type = (a instanceof Piste p) ? p.type.toString() : ((Remontee) a).type.toString();
            String niveau = (a instanceof Piste p) ? p.niveau.toString() : "";
            modeleLiaisons.addRow(new Object[] {a.id, nature, a.depart.id(), a.arrivee.id(), type, niveau,
                    a.longueur + " m", String.format(Locale.FRANCE, "%.1f min", a.duree()),
                    a.ouverte() ? "ouverte" : "fermee"});
        }
    }

    private String liaisonChoisie() {
        int ligne = tableLiaisons.getSelectedRow();
        if (ligne < 0) {
            throw new IllegalArgumentException("Choisissez une liaison dans le tableau.");
        }
        return (String) modeleLiaisons.getValueAt(ligne, 0);
    }

    private void changerEtat(boolean ouvrir) throws IOException {
        String id = liaisonChoisie();
        int ligne = tableLiaisons.getSelectedRow();
        Impact i = controleur.changerEtat(id, ouvrir);
        remplirTableLiaisons();
        tableLiaisons.setRowSelectionInterval(ligne, ligne);
        carte.effacerMarques();
        ecrire(v -> {
            v.message(id + " " + (ouvrir ? "ouverte" : "fermee") + " par " + controleur.gestionnaire()
                    + ". L'etat est a jour pour toutes les sessions.");
            if (i != null) {
                v.message("Consequences de cette fermeture :");
                v.impact(i);
            }
        });
        if (i != null) {
            carte.marquerImpact(i.inaccessibles(), i.sansRetour());
        }
    }

    private void afficherItineraire(Optional<Itineraire> i) {
        ecrire(v -> v.trajet(i));
        carte.effacerMarques();
        i.ifPresent(it -> carte.surligner(it.arcs()));
    }

    private void afficherBilan(Bilan b, Bilan reference) {
        modeleCapacite.setRowCount(0);
        Map<String, Sollicitation> etats = new HashMap<>();
        for (Indicateur i : b.remontees()) {
            modeleCapacite.addRow(new Object[] {i.remontee().id, i.type(), String.format(Locale.FRANCE, "%.0f", i.capacite()),
                    String.format(Locale.FRANCE, "%.0f", i.charge()), String.format(Locale.FRANCE, "%.0f %%", 100 * i.taux()),
                    String.format(Locale.FRANCE, "%.1f min", i.temps()), i.etat().toString(), i.goulotStructurel() ? "oui" : ""});
            etats.put(i.remontee().id, i.etat());
        }
        carte.effacerMarques();
        carte.afficherSollicitation(etats);
        ecrire(v -> {
            if (reference != null) {
                v.bilan(reference);
                v.message("");
            }
            v.bilan(b);
        });
    }

    private void basculerSession() {
        if (controleur.gestionnaire() != null) {
            controleur.deconnecter();
            mettreAJourSession();
            ecrire(v -> v.message("Session fermee : retour a la borne usager."));
            return;
        }
        JTextField identifiant = new JTextField(15);
        JPasswordField motDePasse = new JPasswordField(15);
        JCheckBox creerNouveau = new JCheckBox("Creer ce nouvel identifiant et mot de passe");

        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(formulaire("Identifiant", identifiant, "Mot de passe", motDePasse), BorderLayout.NORTH);
        JPanel options = new JPanel(new GridLayout(1, 1, 2, 4));
        options.setBorder(BorderFactory.createEmptyBorder(0, 12, 4, 12));
        options.add(creerNouveau);
        p.add(options, BorderLayout.SOUTH);

        int choix = JOptionPane.showConfirmDialog(this, p, "Connexion / Creation compte gestionnaire",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choix != JOptionPane.OK_OPTION) {
            return;
        }

        String idSaisi = identifiant.getText().strip();
        String mdpSaisi = new String(motDePasse.getPassword()).strip();

        if (creerNouveau.isSelected()) {
            try {
                controleur.creerCompte(idSaisi, mdpSaisi);
                mettreAJourSession();
                onglets.setSelectedIndex(ONGLET_GESTION);
                ecrire(v -> v.message("Compte gestionnaire cree et enregistre (" + controleur.gestionnaire() + "). Session ouverte."));
            } catch (IllegalArgumentException | IOException ex) {
                erreur(ex.getMessage());
            }
            return;
        }

        if (controleur.connecter(idSaisi, mdpSaisi)) {
            mettreAJourSession();
            onglets.setSelectedIndex(ONGLET_GESTION);
            ecrire(v -> v.message("Session gestionnaire ouverte (" + controleur.gestionnaire() + ")."));
            return;
        }
        int essais = controleur.essaisRates();
        if (essais >= ControleurGraphique.ESSAIS_MAX) {
            erreur("Trop d'essais : connexion bloquee pendant 10 secondes.");
            boutonSession.setEnabled(false);
            javax.swing.Timer t = new javax.swing.Timer(10_000, e -> {
                controleur.debloquer();
                boutonSession.setEnabled(true);
            });
            t.setRepeats(false);
            t.start();
        } else {
            erreur("Identifiant ou mot de passe incorrect (" + essais + "/" + ControleurGraphique.ESSAIS_MAX
                    + "). Cochez 'Creer ce nouvel identifiant' pour creer votre compte.");
        }
    }

    private void mettreAJourSession() {
        boolean gestionnaire = controleur.gestionnaire() != null;
        session.setText(gestionnaire ? "Gestionnaire : " + controleur.gestionnaire() : "Borne usager");
        boutonSession.setText(gestionnaire ? "Deconnexion" : "Connexion gestionnaire");
        onglets.setEnabledAt(ONGLET_GESTION, true);
        onglets.setEnabledAt(ONGLET_CAPACITE, gestionnaire);
        for (JComponent b : boutonsGestionnaire) {
            b.setEnabled(gestionnaire);
        }
        if (!gestionnaire && onglets.getSelectedIndex() == ONGLET_CAPACITE) {
            onglets.setSelectedIndex(0);
        }
    }

    // ---------------------------------------------------------------------
    // Outils
    // ---------------------------------------------------------------------

    /** Action qui peut echouer avec un message pour l'utilisateur. */
    private interface Action {
        void lancer() throws IOException;
    }

    private void executer(Action a) {
        try {
            a.lancer();
        } catch (IllegalArgumentException | IllegalStateException | IOException e) {
            erreur(e.getMessage());
        }
    }

    // les textes sont produits par la vue console, ecrite dans un tampon
    private void ecrire(Consumer<VueConsole> affichage) {
        ByteArrayOutputStream tampon = new ByteArrayOutputStream();
        PrintStream flux = new PrintStream(tampon, true, StandardCharsets.UTF_8);
        affichage.accept(new VueConsole(flux));
        resultats.setText(tampon.toString(StandardCharsets.UTF_8));
        resultats.setCaretPosition(0);
    }

    private void erreur(String message) {
        resultats.setText("Erreur : " + message);
        JOptionPane.showMessageDialog(this, message, "SnowRide", JOptionPane.WARNING_MESSAGE);
    }

    // "BV - Bas du Village (1650 m)" -> "BV"
    private static String id(JComboBox<String> liste) {
        Object choix = liste.getSelectedItem();
        if (choix == null) {
            throw new IllegalArgumentException("Aucun element choisi.");
        }
        String texte = choix.toString();
        int fin = texte.indexOf(' ');
        return fin < 0 ? texte : texte.substring(0, fin);
    }

    /**
     * Ouvre la fenetre.
     *
     * @param dossier domaine charge au demarrage
     */
    public static void ouvrir(Path dossier) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
                new FenetreSnowRide(new ControleurGraphique(), dossier).setVisible(true);
            } catch (IOException | ReflectiveOperationException | UnsupportedLookAndFeelException e) {
                JOptionPane.showMessageDialog(null, "Demarrage impossible : " + e.getMessage(), "SnowRide",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
