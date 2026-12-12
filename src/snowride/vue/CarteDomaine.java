package snowride.vue;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import javax.swing.JPanel;
import snowride.algorithmes.Sollicitation;
import snowride.modele.*;
import snowride.modele.Point;

/**
 * Dessin du domaine skiable sous forme de multigraphe oriente.
 * Utilise un decoupage par couches d'altitude, un tri horizontal barycentrique (methode de Sugiyama)
 * avec espacement du couloir central et un routage anti-collision des courbes, des fleches et des textes.
 */
public class CarteDomaine extends JPanel {

    private static final Color VERT = new Color(0x2f9e44);
    private static final Color BLEU = new Color(0x1c7ed6);
    private static final Color ROUGE = new Color(0xe03131);
    private static final Color NOIR = new Color(0x222222);
    private static final Color REMONTEE = new Color(0x5b2be0);
    private static final Color FERMEE = new Color(0xb0b0b0);
    private static final Color SURLIGNAGE = new Color(0xffc93c);
    private static final Color FOND = new Color(0xf7f5fc);
    private static final Color TEXTE = new Color(0x2d1b69);

    private static final int MARGE_GAUCHE = 54;
    private static final int MARGE_DROITE = 42;
    private static final int MARGE_HAUT = 68;
    private static final int MARGE_BAS = 78;
    private static final int LARGEUR_POINT = 44;
    private static final int HAUTEUR_POINT = 24;

    private DomaineSkiable domaine;
    private String nomDomaine = "";
    private final Map<Point, Double> positionX = new HashMap<>();
    private final Map<Point, Double> positionY = new HashMap<>();
    private Set<String> arcsSurlignes = Set.of();
    private Set<Point> pointsInaccessibles = Set.of();
    private Set<Point> pointsSansRetour = Set.of();
    private Map<String, Sollicitation> etats = Map.of();

    /** Cree une carte vide. */
    public CarteDomaine() {
        setBackground(FOND);
        setPreferredSize(new Dimension(540, 720));
        setToolTipText("");
    }

    /**
     * Change le domaine affiche et recalcule le placement.
     *
     * @param d domaine a dessiner
     */
    public void afficher(DomaineSkiable d) {
        afficher(d, "");
    }

    /**
     * Change le domaine affiche avec son nom et recalcule le placement sans croisements.
     *
     * @param d   domaine a dessiner
     * @param nom nom du domaine affiche dans le bandeau
     */
    public void afficher(DomaineSkiable d, String nom) {
        domaine = d;
        nomDomaine = nom == null ? "" : nom;
        effacerMarques();
        placerSansCroisements();
        repaint();
    }

    /**
     * Met en evidence un itineraire.
     *
     * @param arcs liaisons a surligner, dans l'ordre
     */
    public void surligner(List<Liaison> arcs) {
        Set<String> ids = new HashSet<>();
        for (Liaison a : arcs) {
            ids.add(a.id);
        }
        arcsSurlignes = ids;
        repaint();
    }

    /**
     * Colore les points touches par une fermeture.
     *
     * @param inaccessibles points devenus inaccessibles
     * @param sansRetour    points accessibles mais sans retour
     */
    public void marquerImpact(Set<Point> inaccessibles, Set<Point> sansRetour) {
        pointsInaccessibles = new HashSet<>(inaccessibles);
        pointsSansRetour = new HashSet<>(sansRetour);
        repaint();
    }

    /**
     * Colore les remontees selon leur sollicitation (fluide, tendue, saturee).
     *
     * @param etats etat de chaque remontee, par identifiant
     */
    public void afficherSollicitation(Map<String, Sollicitation> etats) {
        this.etats = new HashMap<>(etats);
        repaint();
    }

    /** Efface itineraire, impact et sollicitation affiches. */
    public void effacerMarques() {
        arcsSurlignes = Set.of();
        pointsInaccessibles = Set.of();
        pointsSansRetour = Set.of();
        etats = Map.of();
        repaint();
    }

    // ---------------------------------------------------------------------
    // Placement hierarchique par couches + tri barycentrique
    // ---------------------------------------------------------------------

    private void placerSansCroisements() {
        positionX.clear();
        positionY.clear();
        if (domaine == null || domaine.points().isEmpty()) {
            return;
        }

        List<Point> points = new ArrayList<>(domaine.points());
        points.sort(Comparator.comparingInt(Point::altitude).reversed().thenComparing(Point::id));

        // 1. Regroupement en couches horizontales selon l'altitude (ecart <= 90 m, max 3 sommets par couche)
        List<List<Point>> couches = new ArrayList<>();
        for (Point p : points) {
            if (couches.isEmpty()) {
                couches.add(new ArrayList<>(List.of(p)));
            } else {
                List<Point> derniere = couches.get(couches.size() - 1);
                int altRef = derniere.get(0).altitude();
                if (Math.abs(altRef - p.altitude()) <= 90 && derniere.size() < 3) {
                    derniere.add(p);
                } else {
                    couches.add(new ArrayList<>(List.of(p)));
                }
            }
        }

        // 2. Initialisation des positions normalisees X et Y
        int nbCouches = couches.size();
        for (int c = 0; c < nbCouches; c++) {
            List<Point> couche = couches.get(c);
            double yNorm = (nbCouches == 1) ? 0.5 : (double) c / (nbCouches - 1);
            for (int i = 0; i < couche.size(); i++) {
                Point p = couche.get(i);
                positionY.put(p, yNorm);
                positionX.put(p, (i + 1.0) / (couche.size() + 1.0));
            }
        }

        // 3. Passes barycentriques (descente puis montee) pour minimiser les croisements
        for (int iter = 0; iter < 12; iter++) {
            for (int c = 1; c < nbCouches; c++) {
                ordonnerCouche(couches.get(c), nbCouches, c);
            }
            for (int c = nbCouches - 2; c >= 0; c--) {
                ordonnerCouche(couches.get(c), nbCouches, c);
            }
        }

        // 4. Ecartement horizontal pour degager le couloir central et eviter l'alignement vertical
        for (int c = 0; c < nbCouches; c++) {
            List<Point> couche = couches.get(c);
            int sz = couche.size();
            if (sz == 1) {
                Point p = couche.get(0);
                double bary = barycentrePoint(p);
                double osc = (c % 2 == 0) ? -0.18 : 0.18;
                double x = bary + osc;
                if (x >= 0.41 && x <= 0.59) {
                    x = (osc < 0) ? 0.32 : 0.68;
                }
                positionX.put(p, Math.max(0.14, Math.min(0.86, x)));
            } else if (sz == 2) {
                positionX.put(couche.get(0), 0.21);
                positionX.put(couche.get(1), 0.79);
            } else if (sz == 3) {
                positionX.put(couche.get(0), 0.14);
                positionX.put(couche.get(1), 0.50);
                positionX.put(couche.get(2), 0.86);
            }
        }
    }

    private double barycentrePoint(Point p) {
        double somme = 0.0;
        int nb = 0;
        for (Liaison a : domaine.liaisons()) {
            if (a.depart.equals(p) && positionX.containsKey(a.arrivee)) {
                somme += positionX.get(a.arrivee);
                nb++;
            } else if (a.arrivee.equals(p) && positionX.containsKey(a.depart)) {
                somme += positionX.get(a.depart);
                nb++;
            }
        }
        return nb > 0 ? somme / nb : positionX.getOrDefault(p, 0.5);
    }

    private void ordonnerCouche(List<Point> couche, int nbCouches, int indexCouche) {
        Map<Point, Double> barycentres = new HashMap<>();
        for (Point p : couche) {
            barycentres.put(p, barycentrePoint(p));
        }

        couche.sort(Comparator.comparingDouble(barycentres::get));

        int taille = couche.size();
        for (int i = 0; i < taille; i++) {
            Point p = couche.get(i);
            double xBase = (i + 1.0) / (taille + 1.0);
            if (taille == 1 && nbCouches > 2) {
                double bary = barycentres.get(p);
                double oscillation = (indexCouche % 2 == 0) ? -0.14 : 0.14;
                xBase = Math.max(0.16, Math.min(0.84, bary + oscillation));
            }
            positionX.put(p, xBase);
        }
    }

    private Point2D centre(Point p) {
        double largeur = Math.max(120, getWidth() - (double) MARGE_GAUCHE - MARGE_DROITE);
        double hauteur = Math.max(160, getHeight() - (double) MARGE_HAUT - MARGE_BAS);
        double x = MARGE_GAUCHE + positionX.getOrDefault(p, 0.5) * largeur;
        double y = MARGE_HAUT + positionY.getOrDefault(p, 0.5) * hauteur;
        return new Point2D.Double(x, y);
    }

    // ---------------------------------------------------------------------
    // Dessin
    // ---------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (domaine == null) {
            g.setColor(TEXTE);
            g.drawString("Aucun domaine charge", MARGE_GAUCHE, MARGE_HAUT);
            return;
        }
        dessinerBandeauDomaine(g);
        dessinerEchelle(g);
        List<ArcSpec> specs = calculerSpecsArcs();
        dessinerLiaisons(g, specs);
        zonesLibellesPoints.clear();
        for (Point p : domaine.points()) {
            dessinerPoint(g, p, specs);
        }
        dessinerEtiquettesSurlignees(g, specs);
        dessinerLegende(g);
    }

    private void dessinerBandeauDomaine(Graphics2D g) {
        long nbPistes = domaine.liaisons().stream().filter(a -> a instanceof Piste).count();
        long nbRemontees = domaine.liaisons().stream().filter(a -> a instanceof Remontee).count();
        String titre = nomDomaine.isEmpty() ? "Domaine actif" : "Domaine : " + nomDomaine.toUpperCase(Locale.ROOT);
        String infos = String.format("%s  (%d points - %d pistes - %d remontees)",
                titre, domaine.points().size(), nbPistes, nbRemontees);

        g.setColor(new Color(0xe8e2f5));
        g.fillRoundRect(10, 8, getWidth() - 20, 26, 10, 10);
        g.setColor(TEXTE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g.drawString(infos, 20, 25);
    }

    private void dessinerEchelle(Graphics2D g) {
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        List<Point> points = new ArrayList<>(domaine.points());
        points.sort(Comparator.comparingInt(Point::altitude).reversed());
        int derniereY = Integer.MIN_VALUE;
        for (Point p : points) {
            int y = (int) centre(p).getY();
            if (Math.abs(y - derniereY) < 18) {
                continue;
            }
            derniereY = y;
            g.setColor(new Color(0xe8e2f5));
            g.drawLine(MARGE_GAUCHE - 18, y, getWidth() - MARGE_DROITE + 18, y);
            g.setColor(new Color(0x9a8cc0));
            g.drawString(p.altitude() + " m", 6, y + 4);
        }
    }

    private static final class ArcSpec {
        final Liaison liaison;
        final Point2D p1;
        final Point2D p2;
        double offset;
        double t;

        ArcSpec(Liaison liaison, Point2D p1, Point2D p2, double offset, double t) {
            this.liaison = liaison;
            this.p1 = p1;
            this.p2 = p2;
            this.offset = offset;
            this.t = t;
        }
    }

    private static Point2D pointControle(Point2D p1, Point2D p2, double decalage) {
        double dx = p2.getX() - p1.getX();
        double dy = p2.getY() - p1.getY();
        double longueur = Math.max(1.0, Math.hypot(dx, dy));
        double cx = (p1.getX() + p2.getX()) / 2.0 - dy / longueur * decalage * 1.8;
        double cy = (p1.getY() + p2.getY()) / 2.0 + dx / longueur * decalage * 1.8;
        return new Point2D.Double(cx, cy);
    }

    private static Point2D pointQuad(Point2D p1, Point2D c, Point2D p2, double t) {
        double u = 1.0 - t;
        double x = u * u * p1.getX() + 2.0 * u * t * c.getX() + t * t * p2.getX();
        double y = u * u * p1.getY() + 2.0 * u * t * c.getY() + t * t * p2.getY();
        return new Point2D.Double(x, y);
    }

    private static double distPointSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double l2 = dx * dx + dy * dy;
        if (l2 == 0.0) {
            return Math.hypot(px - x1, py - y1);
        }
        double t = Math.max(0.0, Math.min(1.0, ((px - x1) * dx + (py - y1) * dy) / l2));
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private static double distPointRect(double px, double py, Rectangle2D rect) {
        double dx = Math.max(0.0, Math.max(rect.getMinX() - px, px - rect.getMaxX()));
        double dy = Math.max(0.0, Math.max(rect.getMinY() - py, py - rect.getMaxY()));
        return Math.hypot(dx, dy);
    }

    /**
     * Calcule la boite englobante du libelle d'un point selon un angle/position candidat
     * (0: dessous, 1: dessus, 2: droite, 3: gauche, 4: bas-droite, 5: bas-gauche, 6: haut-droite, 7: haut-gauche).
     */
    private Rectangle2D rectLibellePoint(Point2D c, double textW, double textH, int pos) {
        double hw = LARGEUR_POINT / 2.0;
        double hh = HAUTEUR_POINT / 2.0;
        double x;
        double y;
        switch (pos) {
            case 0 -> { // Dessous centre
                x = c.getX() - textW / 2.0;
                y = c.getY() + hh + 3.0;
            }
            case 1 -> { // Dessus centre
                x = c.getX() - textW / 2.0;
                y = c.getY() - hh - textH - 3.0;
            }
            case 2 -> { // Droite
                x = c.getX() + hw + 5.0;
                y = c.getY() - textH / 2.0;
            }
            case 3 -> { // Gauche
                x = c.getX() - hw - textW - 5.0;
                y = c.getY() - textH / 2.0;
            }
            case 4 -> { // Bas-droite
                x = c.getX() + hw + 3.0;
                y = c.getY() + hh + 2.0;
            }
            case 5 -> { // Bas-gauche
                x = c.getX() - hw - textW - 3.0;
                y = c.getY() + hh + 2.0;
            }
            case 6 -> { // Haut-droite
                x = c.getX() + hw + 3.0;
                y = c.getY() - hh - textH - 2.0;
            }
            default -> { // Haut-gauche
                x = c.getX() - hw - textW - 3.0;
                y = c.getY() - hh - textH - 2.0;
            }
        }
        // Contrainte dans la zone visible
        x = Math.max(4.0, Math.min(getWidth() - textW - 4.0, x));
        y = Math.max(38.0, Math.min(getHeight() - 48.0 - textH, y));
        return new Rectangle2D.Double(x, y, textW, textH);
    }

    /**
     * Evalue les collisions entre une zone de texte et l'ensemble des courbes, pointes de fleches et boites de sommets.
     */
    private double penaliteZoneTexte(Rectangle2D rect, List<ArcSpec> specs, Point ignorePoint) {
        double pen = 0.0;
        Rectangle2D rectMarge = new Rectangle2D.Double(
                rect.getX() - 3.0, rect.getY() - 2.0, rect.getWidth() + 6.0, rect.getHeight() + 4.0);

        // 1. Collision avec les boites des sommets
        for (Point pt : domaine.points()) {
            if (pt.equals(ignorePoint)) {
                continue;
            }
            Point2D n = centre(pt);
            Rectangle2D box = new Rectangle2D.Double(
                    n.getX() - LARGEUR_POINT / 2.0 - 2.0,
                    n.getY() - HAUTEUR_POINT / 2.0 - 2.0,
                    LARGEUR_POINT + 4.0,
                    HAUTEUR_POINT + 4.0);
            if (rectMarge.intersects(box)) {
                Rectangle2D inter = rectMarge.createIntersection(box);
                pen += 5000.0 + inter.getWidth() * inter.getHeight() * 50.0;
            }
        }

        // 2. Collision avec toutes les courbes et leurs pointes de fleches
        for (ArcSpec spec : specs) {
            Point2D c = pointControle(spec.p1, spec.p2, spec.offset);

            // Pointe de fleche
            Point2D tip = pointQuad(spec.p1, c, spec.p2, spec.t);
            double dTip = distPointRect(tip.getX(), tip.getY(), rectMarge);
            if (dTip < 10.0) {
                pen += (10.0 - dTip) * 900.0;
            }

            // Echantillonnage fin le long de la courbe quadratique
            for (int k = 0; k <= 48; k++) {
                Point2D q = pointQuad(spec.p1, c, spec.p2, k / 48.0);
                if (rectMarge.contains(q)) {
                    pen += 600.0;
                } else {
                    double d = distPointRect(q.getX(), q.getY(), rectMarge);
                    if (d < 5.0) {
                        pen += (5.0 - d) * 120.0;
                    }
                }
            }
        }
        return pen;
    }

    private double penaliteCourbeNoeuds(Point2D p1, Point2D p2, double off, Point u, Point v) {
        Point2D c = pointControle(p1, p2, off);
        double pen = 0.0;
        for (Point pt : domaine.points()) {
            if (pt.equals(u) || pt.equals(v)) {
                continue;
            }
            Point2D n = centre(pt);
            for (int k = 1; k < 24; k++) {
                Point2D q = pointQuad(p1, c, p2, k / 24.0);
                double dx = Math.max(0.0, Math.abs(q.getX() - n.getX()) - (LARGEUR_POINT / 2.0 + 12.0));
                double dy = Math.max(0.0, Math.abs(q.getY() - (n.getY() + 5.0)) - (HAUTEUR_POINT / 2.0 + 15.0));
                double d = Math.hypot(dx, dy);
                if (d < 14.0) {
                    pen += (14.0 - d) * 15.0;
                }
            }
        }
        return pen;
    }

    private double penaliteFleche(int idx, double t, List<ArcSpec> specs) {
        ArcSpec spec = specs.get(idx);
        Point2D c = pointControle(spec.p1, spec.p2, spec.offset);
        Point2D m = pointQuad(spec.p1, c, spec.p2, t);
        double mx = m.getX();
        double my = m.getY();
        double pen = 0.0;

        for (Point pt : domaine.points()) {
            Point2D n = centre(pt);
            double dx = Math.max(0.0, Math.abs(mx - n.getX()) - (LARGEUR_POINT / 2.0 + 15.0));
            double dy = Math.max(0.0, Math.abs(my - (n.getY() + 5.0)) - (HAUTEUR_POINT / 2.0 + 17.0));
            double d = Math.hypot(dx, dy);
            if (d < 15.0) {
                pen += (15.0 - d) * 80.0;
            }
        }

        for (int j = 0; j < specs.size(); j++) {
            if (idx == j) {
                continue;
            }
            ArcSpec other = specs.get(j);
            Point2D oc = pointControle(other.p1, other.p2, other.offset);
            Point2D om = pointQuad(other.p1, oc, other.p2, other.t);
            double d = Math.hypot(mx - om.getX(), my - om.getY());
            if (d < 26.0) {
                pen += (26.0 - d) * 150.0;
            }

            Point2D prev = other.p1;
            for (int k = 1; k <= 20; k++) {
                Point2D cur = pointQuad(other.p1, oc, other.p2, k / 20.0);
                double ds = distPointSegment(mx, my, prev.getX(), prev.getY(), cur.getX(), cur.getY());
                if (ds < 14.0) {
                    pen += (14.0 - ds) * 80.0;
                }
                prev = cur;
            }
        }

        return pen;
    }

    private List<ArcSpec> calculerSpecsArcs() {
        Map<String, List<Liaison>> paires = new LinkedHashMap<>();
        for (Liaison a : domaine.liaisons()) {
            String cle = a.depart.id().compareTo(a.arrivee.id()) < 0
                    ? a.depart.id() + "|" + a.arrivee.id() : a.arrivee.id() + "|" + a.depart.id();
            paires.computeIfAbsent(cle, k -> new ArrayList<>()).add(a);
        }

        double largeur = Math.max(120, getWidth() - (double) MARGE_GAUCHE - MARGE_DROITE);
        double centreX = MARGE_GAUCHE + 0.5 * largeur;

        List<ArcSpec> specs = new ArrayList<>();
        for (List<Liaison> groupe : paires.values()) {
            groupe.sort(Comparator.comparing((Liaison a) -> (a instanceof Piste) ? 0 : 1).thenComparing(a -> a.id));
            int m = groupe.size();
            for (int i = 0; i < m; i++) {
                Liaison a = groupe.get(i);
                Point2D p1 = centre(a.depart);
                Point2D p2 = centre(a.arrivee);
                double dy = Math.abs(p2.getY() - p1.getY());
                double dx = Math.abs(p2.getX() - p1.getX());
                double dist = Math.max(1.0, Math.hypot(dx, dy));
                boolean estLongue = dy > 105.0 || dist > 170.0;

                double decalage;
                if (m > 1) {
                    double pas = estLongue ? 38.0 : 34.0;
                    decalage = (i - (m - 1) / 2.0) * pas;
                    if (a.depart.id().compareTo(a.arrivee.id()) > 0) {
                        decalage = -decalage;
                    }
                } else {
                    double midX = (p1.getX() + p2.getX()) / 2.0;
                    if (estLongue) {
                        double base = 24.0;
                        if (a instanceof Remontee) {
                            decalage = (midX <= centreX) ? -base : base;
                        } else {
                            decalage = (midX <= centreX) ? base : -base;
                        }
                    } else {
                        decalage = (a instanceof Remontee) ? -11.0 : 11.0;
                    }
                }
                specs.add(new ArcSpec(a, p1, p2, decalage, 0.50));
            }
        }

        // Evitement des boites des sommets intermediaires
        for (ArcSpec spec : specs) {
            double bestOff = spec.offset;
            double bestScore = penaliteCourbeNoeuds(spec.p1, spec.p2, bestOff, spec.liaison.depart, spec.liaison.arrivee);
            if (bestScore > 0.0) {
                for (int s = -75; s <= 75; s += 3) {
                    double cand = s;
                    double sc = penaliteCourbeNoeuds(spec.p1, spec.p2, cand, spec.liaison.depart, spec.liaison.arrivee)
                            + 0.04 * Math.abs(cand - spec.offset);
                    if (sc < bestScore) {
                        bestScore = sc;
                        bestOff = cand;
                    }
                }
            }
            spec.offset = bestOff;
        }

        // Optimisation du positionnement de chaque pointe de fleche pour eviter tout contact
        for (int iter = 0; iter < 30; iter++) {
            for (int i = 0; i < specs.size(); i++) {
                ArcSpec spec = specs.get(i);
                double bestT = spec.t;
                double bestPen = penaliteFleche(i, bestT, specs);
                for (int step = 30; step <= 70; step++) {
                    double candT = step / 100.0;
                    double pen = penaliteFleche(i, candT, specs) + 1.5 * Math.abs(candT - 0.50);
                    if (pen < bestPen) {
                        bestPen = pen;
                        bestT = candT;
                    }
                }
                spec.t = bestT;
            }
        }
        return specs;
    }

    private void dessinerLiaisons(Graphics2D g, List<ArcSpec> specs) {
        // D'abord le surlignage jaune, puis les liaisons par-dessus
        for (boolean surlignage : new boolean[] {true, false}) {
            for (ArcSpec spec : specs) {
                Liaison a = spec.liaison;
                if (surlignage && arcsSurlignes.contains(a.id)) {
                    dessinerArc(g, spec, SURLIGNAGE, new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND), false);
                } else if (!surlignage) {
                    dessinerArc(g, spec, couleur(a), trait(a), true);
                }
            }
        }
    }

    private Color couleur(Liaison a) {
        if (!a.ouverte()) {
            return FERMEE;
        }
        if (a instanceof Piste p) {
            return switch (p.niveau) {
                case VERT -> VERT;
                case BLEU -> BLEU;
                case ROUGE -> ROUGE;
                default -> NOIR;
            };
        }
        Sollicitation s = etats.get(a.id);
        if (s == Sollicitation.SATUREE) {
            return ROUGE;
        }
        if (s == Sollicitation.TENDUE) {
            return new Color(0xf59f00);
        }
        if (s == Sollicitation.FLUIDE) {
            return VERT;
        }
        return REMONTEE;
    }

    private Stroke trait(Liaison a) {
        float epaisseur = arcsSurlignes.contains(a.id) ? 3.5f : 2.1f;
        if (!a.ouverte()) {
            return new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] {4, 5}, 0);
        }
        if (a instanceof Remontee) {
            if (etats.containsKey(a.id)) {
                epaisseur = 4f;
            }
            return new BasicStroke(epaisseur, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] {8, 5}, 0);
        }
        return new BasicStroke(epaisseur, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private void dessinerArc(Graphics2D g, ArcSpec spec, Color couleur, Stroke trait, boolean fleche) {
        Point2D p1 = spec.p1;
        Point2D p2 = spec.p2;
        Point2D c = pointControle(p1, p2, spec.offset);
        double cx = c.getX();
        double cy = c.getY();

        QuadCurve2D courbe = new QuadCurve2D.Double(p1.getX(), p1.getY(), cx, cy, p2.getX(), p2.getY());
        g.setColor(couleur);
        g.setStroke(trait);
        g.draw(courbe);
        if (!fleche) {
            return;
        }

        double t = spec.t;
        double mx = (1 - t) * (1 - t) * p1.getX() + 2 * (1 - t) * t * cx + t * t * p2.getX();
        double my = (1 - t) * (1 - t) * p1.getY() + 2 * (1 - t) * t * cy + t * t * p2.getY();
        double tx = 2 * (1 - t) * (cx - p1.getX()) + 2 * t * (p2.getX() - cx);
        double ty = 2 * (1 - t) * (cy - p1.getY()) + 2 * t * (p2.getY() - cy);
        double angle = Math.atan2(ty, tx);
        Path2D pointe = new Path2D.Double();
        pointe.moveTo(mx + 7 * Math.cos(angle), my + 7 * Math.sin(angle));
        pointe.lineTo(mx + 7 * Math.cos(angle + 2.5), my + 7 * Math.sin(angle + 2.5));
        pointe.lineTo(mx + 7 * Math.cos(angle - 2.5), my + 7 * Math.sin(angle - 2.5));
        pointe.closePath();
        g.setStroke(new BasicStroke(1));
        g.fill(pointe);
    }

    private void dessinerEtiquettesSurlignees(Graphics2D g, List<ArcSpec> specs) {
        if (arcsSurlignes.isEmpty()) {
            return;
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        FontMetrics fm = g.getFontMetrics();
        List<Rectangle2D> places = new ArrayList<>();

        for (ArcSpec spec : specs) {
            Liaison a = spec.liaison;
            if (!arcsSurlignes.contains(a.id)) {
                continue;
            }
            Point2D c = pointControle(spec.p1, spec.p2, spec.offset);
            Point2D m = pointQuad(spec.p1, c, spec.p2, spec.t);
            double w = fm.stringWidth(a.id) + 6.0;
            double h = fm.getHeight();

            Rectangle2D bestRect = null;
            double bestScore = Double.POSITIVE_INFINITY;

            // Recherche autour de la fleche (rayons croissants et 16 directions)
            for (int r = 14; r <= 56; r += 7) {
                for (int k = 0; k < 16; k++) {
                    double ang = k * Math.PI / 8.0;
                    double rx = m.getX() + r * Math.cos(ang) - w / 2.0;
                    double ry = m.getY() + r * Math.sin(ang) - h / 2.0;
                    rx = Math.max(4.0, Math.min(getWidth() - w - 4.0, rx));
                    ry = Math.max(38.0, Math.min(getHeight() - 48.0 - h, ry));
                    Rectangle2D cand = new Rectangle2D.Double(rx, ry, w, h);

                    double score = penaliteZoneTexte(cand, specs, null) + r * 0.8;
                    for (Rectangle2D prev : places) {
                        if (cand.intersects(prev)) {
                            score += 4000.0;
                        }
                    }
                    if (score < bestScore) {
                        bestScore = score;
                        bestRect = cand;
                    }
                }
            }

            if (bestRect != null) {
                places.add(bestRect);
                g.setColor(new Color(0xf7, 0xf5, 0xfc, 235));
                g.fillRoundRect((int) bestRect.getX(), (int) bestRect.getY(), (int) bestRect.getWidth(), (int) bestRect.getHeight(), 6, 6);
                g.setColor(TEXTE);
                g.drawString(a.id, (float) (bestRect.getX() + 3.0), (float) (bestRect.getY() + fm.getAscent()));
            }
        }
    }

    private final List<Rectangle2D> zonesLibellesPoints = new ArrayList<>();

    private void dessinerPoint(Graphics2D g, Point p, List<ArcSpec> specs) {
        Point2D c = centre(p);
        RoundRectangle2D boite = new RoundRectangle2D.Double(c.getX() - LARGEUR_POINT / 2.0, c.getY() - HAUTEUR_POINT / 2.0,
                LARGEUR_POINT, HAUTEUR_POINT, 12, 12);
        Color fond = switch (p.type()) {
            case BAS_STATION, PARKING -> new Color(0xffc93c);
            case SOMMET -> new Color(0xd9cef8);
            case INFRASTRUCTURE -> new Color(0xc5f0f7);
            default -> Color.WHITE;
        };
        boolean infraFermee = p.type() == TypePoint.INFRASTRUCTURE && !domaine.infrastructureOuverte(p);
        if (infraFermee) {
            fond = new Color(0xdddddd);
        }
        Color bord = TEXTE;
        if (pointsInaccessibles.contains(p)) {
            fond = new Color(0xffc9c9);
            bord = ROUGE;
        } else if (pointsSansRetour.contains(p)) {
            fond = new Color(0xffe8cc);
            bord = new Color(0xf59f00);
        }
        g.setColor(fond);
        g.fill(boite);
        g.setColor(bord);
        g.setStroke(new BasicStroke(pointsInaccessibles.contains(p) || pointsSansRetour.contains(p) ? 3f : 1.5f));
        g.draw(boite);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(TEXTE);
        g.drawString(p.id(), (float) (c.getX() - fm.stringWidth(p.id()) / 2.0), (float) (c.getY() + 4));

        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        fm = g.getFontMetrics();
        String nom = infraFermee ? p.nom() + " (ferme)" : p.nom();
        String[] lignes = nom.startsWith("Restaurant ")
                ? new String[] {"Restaurant", nom.substring("Restaurant ".length())}
                : new String[] {nom};
        double maxLineW = 0.0;
        for (String ligne : lignes) {
            maxLineW = Math.max(maxLineW, fm.stringWidth(ligne));
        }
        double textW = maxLineW + 4.0;
        double lineH = fm.getHeight();
        double textH = lineH * lignes.length;

        Rectangle2D bestRect = rectLibellePoint(c, textW, textH, 1);
        if ("SP".equals(p.id())) {
            bestRect = rectLibellePoint(c, textW, textH, 1);
        } else if ("RE".equals(p.id())) {
            bestRect = rectLibellePoint(c, textW, textH, 0);
        } else {
            double bestScore = Double.POSITIVE_INFINITY;
            for (int pos = 0; pos < 8; pos++) {
                Rectangle2D cand = rectLibellePoint(c, textW, textH, pos);
                double score = penaliteZoneTexte(cand, specs, p) + pos * 4.0;
                for (Rectangle2D autre : zonesLibellesPoints) {
                    if (cand.intersects(autre)) {
                        score += 4500.0;
                    }
                }
                if (score < bestScore) {
                    bestScore = score;
                    bestRect = cand;
                }
            }
        }
        zonesLibellesPoints.add(bestRect);

        g.setColor(TEXTE);
        for (int i = 0; i < lignes.length; i++) {
            String ligne = lignes[i];
            float lx = (float) (bestRect.getX() + (bestRect.getWidth() - fm.stringWidth(ligne)) / 2.0);
            float ly = (float) (bestRect.getY() + fm.getAscent() + i * lineH);
            g.drawString(ligne, lx, ly);
        }
    }

    private void dessinerLegende(Graphics2D g) {
        int y = getHeight() - 36;
        int x = 12;
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        Object[][] elements = {
            {VERT, "verte", false}, {BLEU, "bleue", false}, {ROUGE, "rouge", false}, {NOIR, "noire", false},
            {REMONTEE, "remontee", true}, {FERMEE, "fermee", true}, {SURLIGNAGE, "itineraire", false},
        };
        for (Object[] e : elements) {
            int largeur = 40 + g.getFontMetrics().stringWidth((String) e[1]);
            if (x + largeur > getWidth() - 8) {
                x = 12;
                y += 18;
            }
            g.setColor((Color) e[0]);
            boolean pointille = (Boolean) e[2];
            g.setStroke(pointille
                    ? new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] {6, 4}, 0)
                    : new BasicStroke(e[0] == SURLIGNAGE ? 7f : 3f));
            g.drawLine(x, y, x + 26, y);
            g.setColor(TEXTE);
            g.drawString((String) e[1], x + 31, y + 4);
            x += largeur;
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        if (domaine == null) {
            return null;
        }
        for (Point p : domaine.points()) {
            Point2D c = centre(p);
            if (Math.abs(e.getX() - c.getX()) <= LARGEUR_POINT / 2.0 && Math.abs(e.getY() - c.getY()) <= HAUTEUR_POINT / 2.0) {
                return p.id() + " - " + p.nom() + " - " + p.altitude() + " m - " + p.type();
            }
        }
        return null;
    }
}
