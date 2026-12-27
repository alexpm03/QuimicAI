package com.iaimagenes.backend.portal;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * En la versión publicada, Spring Boot sirve también el portal de Angular (el Dockerfile lo copia en static/).
 * Las páginas de Angular no existen como archivos: al abrir /laboratorio directamente hay que devolver
 * index.html y que Angular elija la página. En desarrollo no se usa: el portal lo sirve ng serve.
 */
@Controller
public class PortalController {

    @GetMapping({"/progreso", "/entrar", "/identificar", "/laboratorio"})
    public String portal() {
        return "forward:/index.html";
    }
}
