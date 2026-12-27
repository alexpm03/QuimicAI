package com.iaimagenes.backend.practica;

import org.openscience.cdk.depict.DepictionGenerator;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.layout.StructureDiagramGenerator;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;
import org.springframework.stereotype.Component;

/** Dibuja las soluciones en SVG. Las letras van como trazos, así que se ven igual en cualquier navegador. */
@Component
public class Dibujante {

    public String svg(String smiles) {
        try {
            IAtomContainer molecula = new SmilesParser(SilentChemObjectBuilder.getInstance()).parseSmiles(smiles);
            new StructureDiagramGenerator().generateCoordinates(molecula);
            return new DepictionGenerator().withAtomColors().withTerminalCarbons().withZoom(2.5)
                    .depict(molecula).toSvgStr("px");
        } catch (CDKException e) {
            throw new IllegalStateException("No se ha podido dibujar " + smiles, e);
        }
    }
}
