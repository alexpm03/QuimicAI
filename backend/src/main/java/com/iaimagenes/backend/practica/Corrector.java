package com.iaimagenes.backend.practica;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.openscience.cdk.aromaticity.Aromaticity;
import org.openscience.cdk.aromaticity.ElectronDonation;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.graph.ConnectivityChecker;
import org.openscience.cdk.graph.Cycles;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smarts.SmartsPattern;
import org.openscience.cdk.smiles.SmiFlavor;
import org.openscience.cdk.smiles.SmilesGenerator;
import org.openscience.cdk.smiles.SmilesParser;
import org.openscience.cdk.tools.manipulator.AtomContainerManipulator;
import org.springframework.stereotype.Component;

/**
 * Compara la molécula que ha dibujado el estudiante con la que se pide y, si no es la misma, explica en qué
 * se diferencian sin dar la solución. De lo más básico a lo más fino:
 *
 *   1. ¿es una molécula posible? (una sola pieza, ningún átomo con enlaces de más)
 *   2. ¿tiene los átomos que toca?
 *   3. ¿tiene los enlaces dobles, triples y anillos que toca? (se ve en los hidrógenos)
 *   4. ¿es un isómero con otro grupo funcional?
 *   5. ¿es un isómero con la cadena o las posiciones cambiadas?
 *
 * Dos dibujos son la misma molécula si tienen el mismo SMILES canónico: da igual por qué átomo se empiece
 * o cómo se giren. No se mira la estereoquímica (cis/trans, R/S), porque los nombres no la piden.
 */
@Component
public class Corrector {

    public enum Fallo { NO_VALIDA, ATOMOS, ENLACES, GRUPO_FUNCIONAL, POSICION }

    /** fallo es null si es correcta. */
    public record Correccion(boolean correcta, Fallo fallo, String mensaje) {}

    private static final Map<String, String> ELEMENTOS = new LinkedHashMap<>();
    // Enlaces que puede formar cada átomo neutro
    private static final Map<String, Integer> VALENCIAS = Map.of("C", 4, "N", 3, "O", 2, "F", 1, "Cl", 1, "Br", 1, "I", 1);
    private static final Map<String, SmartsPattern> GRUPOS = new LinkedHashMap<>();

    static {
        ELEMENTOS.put("C", "carbono");
        ELEMENTOS.put("O", "oxígeno");
        ELEMENTOS.put("N", "nitrógeno");
        ELEMENTOS.put("F", "flúor");
        ELEMENTOS.put("Cl", "cloro");
        ELEMENTOS.put("Br", "bromo");
        ELEMENTOS.put("I", "yodo");

        grupo("un ácido carboxílico", "[CX3](=O)[OX2H1]");
        grupo("un éster", "[CX3](=O)[OX2H0][#6]");
        grupo("una amida", "[CX3](=O)[NX3]");
        grupo("un aldehído", "[CX3H1,CX3H2](=O)[#6,#1,H]");
        grupo("una cetona", "[#6][CX3](=O)[#6]");
        grupo("un fenol", "c[OX2H1]");
        grupo("un alcohol", "[C;!$(C=O)][OX2H1]");
        grupo("un éter", "[#6;!$(C=O)][OX2H0][#6;!$(C=O)]");
        grupo("una amina", "[NX3;!$(NC=O)][#6]");
        grupo("un triple enlace", "C#C");
        grupo("un anillo aromático", "c1ccccc1");
        grupo("un doble enlace entre carbonos", "C=C");
    }

    private static void grupo(String nombre, String smarts) {
        GRUPOS.put(nombre, SmartsPattern.create(smarts));
    }

    public Correccion corregir(String respuesta, String solucion) {
        IAtomContainer dibujada;
        try {
            dibujada = leer(respuesta);
        } catch (CDKException e) {
            return fallo(Fallo.NO_VALIDA, "No entiendo ese dibujo. Revisa que todos los átomos estén unidos por enlaces.");
        }
        if (dibujada.isEmpty()) {
            return fallo(Fallo.NO_VALIDA, "Dibuja la molécula antes de comprobarla.");
        }
        if (!ConnectivityChecker.isConnected(dibujada)) {
            return fallo(Fallo.NO_VALIDA, "Hay piezas sueltas: la molécula tiene que ser una sola.");
        }
        String imposible = atomoImposible(dibujada);
        if (imposible != null) {
            return fallo(Fallo.NO_VALIDA, imposible);
        }

        IAtomContainer pedida;
        try {
            pedida = leer(solucion);
            if (canonico(dibujada).equals(canonico(pedida))) {
                return new Correccion(true, null, "¡Correcto!");
            }
        } catch (CDKException e) {
            throw new IllegalStateException("No se ha podido comparar con la solución " + solucion, e);
        }

        String atomos = diferenciaDeAtomos(dibujada, pedida);
        if (atomos != null) {
            return fallo(Fallo.ATOMOS, atomos);
        }
        int hidrogenosDeMas = hidrogenos(dibujada) - hidrogenos(pedida);
        if (hidrogenosDeMas > 0) {
            return fallo(Fallo.ENLACES, "Los átomos están bien, pero te falta algún enlace doble o triple, o cerrar un anillo.");
        }
        if (hidrogenosDeMas < 0) {
            return fallo(Fallo.ENLACES, "Los átomos están bien, pero te sobra algún enlace doble o triple, o un anillo.");
        }
        return isomero(dibujada, pedida);
    }

    /** El SMILES canónico de una molécula: igual para todas las formas de dibujarla. */
    public String canonico(String smiles) throws CDKException {
        return canonico(leer(smiles));
    }

    private static Correccion isomero(IAtomContainer dibujada, IAtomContainer pedida) {
        Set<String> tiene = grupos(dibujada);
        Set<String> debeTener = grupos(pedida);
        Set<String> sobran = new LinkedHashSet<>(tiene);
        sobran.removeAll(debeTener);
        Set<String> faltan = new LinkedHashSet<>(debeTener);
        faltan.removeAll(tiene);
        String base = "La fórmula molecular es la misma, pero es un isómero: ";
        if (!sobran.isEmpty() && !faltan.isEmpty()) {
            return fallo(Fallo.GRUPO_FUNCIONAL,
                    base + "has dibujado " + unir(sobran) + " y el nombre pide " + unir(faltan) + ".");
        }
        if (!faltan.isEmpty()) {
            return fallo(Fallo.GRUPO_FUNCIONAL, base + "falta " + unir(faltan) + ".");
        }
        if (!sobran.isEmpty()) {
            return fallo(Fallo.GRUPO_FUNCIONAL, base + "sobra " + unir(sobran) + ".");
        }
        return fallo(Fallo.POSICION, base + "revisa la longitud de la cadena principal y la posición de cada grupo.");
    }

    private static Set<String> grupos(IAtomContainer molecula) {
        Set<String> encontrados = new LinkedHashSet<>();
        GRUPOS.forEach((nombre, patron) -> {
            if (patron.matches(molecula)) {
                encontrados.add(nombre);
            }
        });
        return encontrados;
    }

    private static String diferenciaDeAtomos(IAtomContainer dibujada, IAtomContainer pedida) {
        Map<String, Integer> tiene = contar(dibujada);
        Map<String, Integer> debeTener = contar(pedida);
        List<String> sobran = new ArrayList<>();
        List<String> faltan = new ArrayList<>();
        Set<String> simbolos = new LinkedHashSet<>(ELEMENTOS.keySet());
        simbolos.addAll(new TreeSet<>(tiene.keySet()));
        for (String simbolo : simbolos) {
            int diferencia = tiene.getOrDefault(simbolo, 0) - debeTener.getOrDefault(simbolo, 0);
            if (diferencia > 0) {
                sobran.add(cantidad(diferencia, simbolo));
            } else if (diferencia < 0) {
                faltan.add(cantidad(-diferencia, simbolo));
            }
        }
        if (sobran.isEmpty() && faltan.isEmpty()) {
            return null;
        }
        if (faltan.isEmpty()) {
            return "Te sobra: " + unir(sobran) + ".";
        }
        return "Te falta: " + unir(faltan) + (sobran.isEmpty() ? "." : ". Y te sobra: " + unir(sobran) + ".");
    }

    private static String cantidad(int numero, String simbolo) {
        String nombre = ELEMENTOS.getOrDefault(simbolo, simbolo);
        return numero + " " + nombre + (numero > 1 && ELEMENTOS.containsKey(simbolo) ? plural(nombre) : "");
    }

    private static String plural(String nombre) {
        return nombre.endsWith("r") ? "es" : "s";
    }

    private static Map<String, Integer> contar(IAtomContainer molecula) {
        Map<String, Integer> cuenta = new LinkedHashMap<>();
        for (IAtom atomo : molecula.atoms()) {
            cuenta.merge(atomo.getSymbol(), 1, Integer::sum);
        }
        return cuenta;
    }

    private static int hidrogenos(IAtomContainer molecula) {
        int total = 0;
        for (IAtom atomo : molecula.atoms()) {
            total += atomo.getImplicitHydrogenCount();
        }
        return total;
    }

    /** Un átomo neutro con más enlaces de los que puede formar, o null si todos son posibles. */
    private static String atomoImposible(IAtomContainer molecula) {
        for (IAtom atomo : molecula.atoms()) {
            Integer valencia = VALENCIAS.get(atomo.getSymbol());
            if (valencia == null || atomo.getFormalCharge() != 0) {
                continue;
            }
            int enlaces = atomo.getImplicitHydrogenCount();
            for (var enlace : atomo.bonds()) {
                enlaces += enlace.getOrder().numeric();
            }
            if (enlaces > valencia) {
                return "Hay un " + ELEMENTOS.get(atomo.getSymbol()) + " con " + enlaces + " enlaces, y "
                        + (valencia == 1 ? "solo puede formar 1." : "como mucho puede formar " + valencia + ".");
            }
        }
        return null;
    }

    private static IAtomContainer leer(String smiles) throws CDKException {
        IAtomContainer molecula = new SmilesParser(SilentChemObjectBuilder.getInstance()).parseSmiles(smiles.trim());
        // Los H dibujados a mano pasan a ser implícitos, como en cualquier fórmula semidesarrollada
        molecula = AtomContainerManipulator.suppressHydrogens(molecula);
        // Un benceno se puede dibujar con los dobles enlaces en dos posiciones: marcarlo como aromático las iguala
        new Aromaticity(ElectronDonation.daylight(), Cycles.or(Cycles.all(), Cycles.relevant())).apply(molecula);
        return molecula;
    }

    private static String canonico(IAtomContainer molecula) throws CDKException {
        return new SmilesGenerator(SmiFlavor.Unique | SmiFlavor.UseAromaticSymbols).create(molecula);
    }

    private static String unir(Iterable<String> partes) {
        List<String> lista = new ArrayList<>();
        partes.forEach(lista::add);
        if (lista.size() == 1) {
            return lista.get(0);
        }
        return String.join(", ", lista.subList(0, lista.size() - 1)) + " y " + lista.get(lista.size() - 1);
    }

    private static Correccion fallo(Fallo fallo, String mensaje) {
        return new Correccion(false, fallo, mensaje);
    }
}
