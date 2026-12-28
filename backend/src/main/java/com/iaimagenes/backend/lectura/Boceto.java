package com.iaimagenes.backend.lectura;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmiFlavor;
import org.openscience.cdk.smiles.SmilesGenerator;

/** Los átomos y enlaces leídos en la foto, con su sitio en ella. Puede no ser una molécula posible. */
record Boceto(List<Atomo> atomos, List<Enlace> enlaces) {

    /** seguridad: entre 0 y 1, cuánto se fía la red de que ahí hay un átomo. */
    record Atomo(String simbolo, double x, double y, double seguridad) {}

    /** orden: 1, 2, 3 o ANILLO, los de un benceno dibujado con el círculo dentro. */
    record Enlace(int a, int b, int orden, double seguridad) {}

    static final int ANILLO = 4;
    private static final Map<String, Integer> VALENCIAS =
            Map.of("H", 1, "C", 4, "N", 3, "O", 2, "F", 1, "Cl", 1, "Br", 1, "I", 1);

    /** Separa los grupos leídos de una vez (CO, CHO y COOH) en sus átomos. */
    Boceto separarGrupos() {
        double largo = largoDeEnlace();
        List<Atomo> nuevos = new ArrayList<>(atomos);
        List<Enlace> todos = new ArrayList<>(enlaces);
        for (int i = 0; i < atomos.size(); i++) {
            Atomo grupo = atomos.get(i);
            if (!List.of("CO", "CHO", "COOH").contains(grupo.simbolo())) {
                continue;
            }
            nuevos.set(i, new Atomo("C", grupo.x(), grupo.y(), grupo.seguridad()));
            double libre = direccionLibre(i);
            // Con dos huecos, uno a cada lado de la dirección libre; con uno, justo en ella
            double[] giros = grupo.simbolo().equals("COOH") ? new double[] {-Math.PI / 3, Math.PI / 3} : new double[] {0};
            for (int k = 0; k < giros.length; k++) {
                double angulo = libre + giros[k];
                todos.add(new Enlace(i, nuevos.size(), k == 0 ? 2 : 1, grupo.seguridad()));
                nuevos.add(new Atomo("O", grupo.x() + largo * Math.cos(angulo), grupo.y() + largo * Math.sin(angulo),
                        grupo.seguridad()));
            }
        }
        return new Boceto(nuevos, todos);
    }

    /** Cambia los enlaces de anillo por simples y dobles alternos, si se puede. */
    Boceto alternarAnillos() {
        Map<Integer, List<Integer>> vecinos = new HashMap<>();
        for (Enlace e : enlaces) {
            if (e.orden() == ANILLO) {
                vecinos.computeIfAbsent(e.a(), k -> new ArrayList<>()).add(e.b());
                vecinos.computeIfAbsent(e.b(), k -> new ArrayList<>()).add(e.a());
            }
        }
        if (vecinos.isEmpty()) {
            return this;
        }
        int[] pareja = new int[atomos.size()];
        Arrays.fill(pareja, -1);
        emparejar(new ArrayList<>(vecinos.keySet()), 0, vecinos, pareja);
        return new Boceto(atomos, enlaces.stream()
                .map(e -> e.orden() == ANILLO ? new Enlace(e.a(), e.b(), pareja[e.a()] == e.b() ? 2 : 1, e.seguridad()) : e)
                .toList());
    }

    private static boolean emparejar(List<Integer> pendientes, int desde, Map<Integer, List<Integer>> vecinos, int[] pareja) {
        while (desde < pendientes.size() && pareja[pendientes.get(desde)] >= 0) {
            desde++;
        }
        if (desde == pendientes.size()) {
            return true;
        }
        int a = pendientes.get(desde);
        for (int b : vecinos.get(a)) {
            if (pareja[b] < 0) {
                pareja[a] = b;
                pareja[b] = a;
                if (emparejar(pendientes, desde + 1, vecinos, pareja)) {
                    return true;
                }
                pareja[a] = -1;
                pareja[b] = -1;
            }
        }
        return false;
    }

    /** Una sola pieza y ningún átomo con enlaces de más. */
    boolean esPosible() {
        if (atomos.isEmpty()) {
            return false;
        }
        int[] usados = new int[atomos.size()];
        int[] pieza = new int[atomos.size()];
        Arrays.setAll(pieza, i -> i);
        for (Enlace e : enlaces) {
            usados[e.a()] += e.orden();
            usados[e.b()] += e.orden();
            int de = pieza[e.a()];
            int a = pieza[e.b()];
            for (int i = 0; i < pieza.length; i++) {
                if (pieza[i] == de) {
                    pieza[i] = a;
                }
            }
        }
        for (int i = 0; i < usados.length; i++) {
            if (usados[i] > VALENCIAS.get(atomos.get(i).simbolo()) || pieza[i] != pieza[0]) {
                return false;
            }
        }
        return true;
    }

    /** Lo menos seguro de la lectura: con que un enlace esté mal, la molécula es otra. */
    double seguridad() {
        double menor = 1;
        for (Atomo a : atomos) {
            menor = Math.min(menor, a.seguridad());
        }
        for (Enlace e : enlaces) {
            menor = Math.min(menor, e.seguridad());
        }
        return atomos.isEmpty() ? 0 : menor;
    }

    String smiles() {
        IAtomContainer molecula = SilentChemObjectBuilder.getInstance().newAtomContainer();
        int[] usados = new int[atomos.size()];
        for (Enlace e : enlaces) {
            usados[e.a()] += e.orden();
            usados[e.b()] += e.orden();
        }
        for (int i = 0; i < atomos.size(); i++) {
            String simbolo = atomos.get(i).simbolo();
            IAtom atomo = molecula.getBuilder().newInstance(IAtom.class, simbolo);
            atomo.setImplicitHydrogenCount(Math.max(0, VALENCIAS.get(simbolo) - usados[i]));
            molecula.addAtom(atomo);
        }
        for (Enlace e : enlaces) {
            molecula.addBond(e.a(), e.b(), switch (e.orden()) {
                case 2 -> IBond.Order.DOUBLE;
                case 3 -> IBond.Order.TRIPLE;
                default -> IBond.Order.SINGLE;
            });
        }
        try {
            return new SmilesGenerator(SmiFlavor.Generic).create(molecula);
        } catch (CDKException e) {
            throw new IllegalStateException("No se ha podido escribir la molécula leída", e);
        }
    }

    /** Archivo MOL (V2000) con los átomos donde estaban en el papel, para abrirlo en el editor. */
    String mol() {
        // El editor espera enlaces de 1,5 y la vertical hacia arriba
        double k = 1.5 / largoDeEnlace();
        StringBuilder texto = new StringBuilder("\n  QuimicAI\n\n");
        texto.append(String.format(Locale.ROOT, "%3d%3d  0  0  0  0  0  0  0  0999 V2000\n", atomos.size(), enlaces.size()));
        for (Atomo a : atomos) {
            texto.append(String.format(Locale.ROOT, "%10.4f%10.4f%10.4f %-3s 0  0  0  0  0  0  0  0  0  0  0  0\n",
                    a.x() * k, -a.y() * k, 0.0, a.simbolo()));
        }
        for (Enlace e : enlaces) {
            texto.append(String.format(Locale.ROOT, "%3d%3d%3d  0  0  0  0\n", e.a() + 1, e.b() + 1, e.orden()));
        }
        return texto.append("M  END\n").toString();
    }

    double largoDeEnlace() {
        double[] largos = enlaces.stream()
                .mapToDouble(e -> Math.hypot(atomos.get(e.a()).x() - atomos.get(e.b()).x(),
                        atomos.get(e.a()).y() - atomos.get(e.b()).y()))
                .filter(largo -> largo > 0)
                .sorted().toArray();
        return largos.length == 0 ? 1 : largos[largos.length / 2];
    }

    /** Hacia dónde queda más sitio alrededor de un átomo, en radianes: lo contrario de sus vecinos. */
    private double direccionLibre(int i) {
        double dx = 0;
        double dy = 0;
        Atomo yo = atomos.get(i);
        for (Enlace e : enlaces) {
            if (e.a() == i || e.b() == i) {
                Atomo otro = atomos.get(e.a() == i ? e.b() : e.a());
                double largo = Math.max(1e-6, Math.hypot(otro.x() - yo.x(), otro.y() - yo.y()));
                dx -= (otro.x() - yo.x()) / largo;
                dy -= (otro.y() - yo.y()) / largo;
            }
        }
        // Entre dos vecinos enfrentados (CH3-CO-CH3) no gana ninguna dirección: hacia arriba
        return Math.hypot(dx, dy) < 0.2 ? -Math.PI / 2 : Math.atan2(dy, dx);
    }
}
