package com.iaimagenes.backend.entrenamiento;

import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openscience.cdk.depict.DepictionGenerator;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.layout.StructureDiagramGenerator;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;

/**
 * Dibuja las imágenes de ejemplo del portal, para poder probarlo sin buscar una fórmula.
 * Son dibujos de CDK, el mismo programa con el que se entrena la red: son casos fáciles y no sirven para
 * medir el acierto (para eso está EvaluarPruebas). La histamina no está en la lista de compuestos a propósito.
 */
public class GenerarEjemplos {

    static final Map<String, String> EJEMPLOS = new LinkedHashMap<>();
    static {
        EJEMPLOS.put("cafeina", "CN1C=NC2=C1C(=O)N(C(=O)N2C)C");
        EJEMPLOS.put("aspirina", "CC(=O)OC1=CC=CC=C1C(=O)O");
        EJEMPLOS.put("paracetamol", "CC(=O)NC1=CC=C(C=C1)O");
        EJEMPLOS.put("dopamina", "C1=CC(=C(C=C1CCN)O)O");
        EJEMPLOS.put("histamina", "C1=C(NC=N1)CCN");
    }

    public static void main(String[] args) throws Exception {
        Path carpeta = Path.of("../frontend/public/ejemplos");
        Files.createDirectories(carpeta);
        SmilesParser parser = new SmilesParser(SilentChemObjectBuilder.getInstance());
        DepictionGenerator generador = new DepictionGenerator(new Font(Font.SANS_SERIF, Font.PLAIN, 14))
                .withSize(400, 400)
                .withFillToFit()
                .withMargin(20)
                .withAtomColors();
        for (Map.Entry<String, String> ejemplo : EJEMPLOS.entrySet()) {
            IAtomContainer molecula = parser.parseSmiles(ejemplo.getValue());
            new StructureDiagramGenerator().generateCoordinates(molecula);
            generador.depict(molecula).writeTo(carpeta.resolve(ejemplo.getKey() + ".png").toString());
        }
        System.out.println("Ejemplos guardados en " + carpeta.toAbsolutePath().normalize());
    }
}
