# QuimicAI: practica formulación orgánica

[![Pruebas](https://github.com/alexpm03/QuimicAI/actions/workflows/ci.yml/badge.svg)](https://github.com/alexpm03/QuimicAI/actions/workflows/ci.yml)

Web para estudiantes de química: te da el nombre de una molécula, la haces **en papel, subes la foto** y una red
neuronal la lee y te la corrige. Si fallas, te explica en qué: *«es un isómero: has dibujado un éter y el nombre pide un
alcohol»*. También se puede dibujar en la propia web.

![Una fórmula hecha a mano, lo que la red ha leído en ella y la corrección](docs/foto.png)

- **Lee átomos y enlaces, no elige de una lista**, así que también entiende las respuestas equivocadas.
  Con 512 dibujos hechos a mano que no vio al entrenar: 94 % de moléculas exactas si solo hay carbono e hidrógeno y
  83 % si hay O, N o halógenos ([detalles y límites](#la-red-que-lee-fórmulas-a-mano)).

- **Corrige moléculas, no textos.** Da igual por qué átomo empieces o cómo la gires: se comparan las estructuras.
- **79 ejercicios en 12 temas**, cada uno verificado en las pruebas con un programa independiente
  ([OPSIN](https://opsin.ch.cam.ac.uk)).
- **Repaso espaciado**: con una cuenta, lo que fallas vuelve pronto y lo que aciertas se va espaciando.
- **La primera versión**, que reconoce 30 compuestos en imágenes, sigue en la página «Identificar»
  ([cómo se hizo](#el-reconocimiento-de-30-compuestos)).

**Tecnologías:** Java 21, Spring Boot 4 (Security, Data JPA), PostgreSQL, Flyway, CDK, DJL (PyTorch), Angular 22,
Python (solo para entrenar), Docker y GitHub Actions.

## Pruébalo

Solo hace falta Docker.

```bash
git clone https://github.com/alexpm03/QuimicAI.git && cd QuimicAI
docker compose up --build      # http://localhost:8080
```

## La red que lee fórmulas a mano

La primera versión elegía entre 30 compuestos. Para corregir ejercicios eso no sirve: si dibujas mal la molécula, te diría
la más parecida de su lista en vez de ver tu fallo. Esta red (1,75 millones de pesos, 7 MB) marca en la foto **dónde hay
átomos, dónde hay enlaces y a qué átomos une cada uno**; con eso se reconstruye la molécula, sea cual sea.

1. **Limpiar** (`Foto`): se divide cada píxel por la media de los de alrededor, que quita sombras y cuadrículas suaves.
2. **Leer** (`Rejilla`, `Boceto`): la red mira la foto entera, localiza la molécula y la vuelve a mirar de cerca cinco
   veces, con distinto tamaño y giro. Gana la molécula en la que coinciden más miradas (`LectorMoleculas`).
3. **Enseñar**: lo leído se pinta sobre la foto y se abre en el editor. Si la red se equivoca, lo arreglas antes de
   comprobar: un fallo de lectura no cuenta como fallo tuyo.

**Con qué aprendió.** Con unos 400.000 dibujos inventados sobre la marcha (`reconocedor/dibujar.py`): moléculas al azar, en
esqueleto (zigzag) o semidesarrolladas (CH₃–CH₂–OH), con pulso tembloroso, 86 fuentes de letra manuscrita, sombras, cuadrículas y
lo que se transparenta de la otra cara. Después, mezclados con 551 dibujos reales. De esos solo se sabía qué molécula eran,
no dónde estaba cada átomo: la propia red los localizó, y se usaron solo aquellos en los que leía la molécula correcta.

**Examen**, con el código del servidor. Solo cuenta si la molécula leída es exactamente la dibujada:

| Dibujos de otras personas | Aciertos |
|---|---|
| [ChemPix](https://github.com/mtzgroup/ChemPixCH), hidrocarburos fotografiados en papel | 189 de 200 (94 %) |
| [DECIMER](https://zenodo.org/records/6456306), con O, N y halógenos, hasta 14 átomos y sin cuñas | 260 de 312 (83 %) |
| Las que la web no marca como dudosas, de las dos colecciones | 364 de 373 (98 %) |

El examen no se usó para entrenar ni para decidir nada: para eso había otros 289 dibujos. La red de 30 compuestos no podía
acertar ninguna, porque ninguna está en su lista.

**Límites que conviene saber:**
- Los dos conjuntos son de fórmulas en esqueleto. Las **semidesarrolladas solo se han medido con dibujos inventados**
  (148 de 174); falta probarlas con fotos de estudiantes.
- En cada colección es probable que haya personas con dibujos tanto en el entrenamiento como en el examen (nunca la misma
  molécula), así que con una letra nueva puede acertar menos.
- Lee una fórmula por foto. No lee cargas ni otros elementos, y si un enlace está dibujado como cuña puede saltárselo
  sin avisar.

Para repetirlo, hacen falta [Google Fonts](https://github.com/google/fonts) y las dos colecciones de arriba:

```bash
cd reconocedor && pip install -r requirements.txt
python entrenar.py  --fuentes fonts/ofl --fondos chempix/backgrounds --salida pesos.pt --lote 16 --imagenes 400000
python localizar.py --pesos pesos.pt --chempix chempix --decimer decimer --salida reales.pt
python entrenar.py  --fuentes fonts/ofl --fondos chempix/backgrounds --inicio pesos.pt --reales reales.pt --salida final.pt
python medir.py     --pesos final.pt --chempix chempix --decimer decimer --parte examen
python exportar.py  final.pt ../modelo_lectora/lectora.pt      # con PyTorch 2.5.1, la versión que usa el servidor
```

La que está publicada se entrenó en una sola pasada de unas tres horas en 4 núcleos, sin tarjeta gráfica, parándola tres
veces: una para mejorar los dibujos inventados y dos para añadir dibujos reales.

## La práctica por dentro

**El corrector** (`Corrector`) convierte cada molécula en su SMILES canónico, que es el mismo para todos los dibujos
posibles. Si no coinciden, busca el fallo de lo más básico a lo más fino, sin dar la solución: átomos con enlaces
imposibles, átomos que faltan o sobran, enlaces dobles o anillos, grupo funcional equivocado y posición.
No tiene en cuenta la estereoquímica (cis/trans, R/S).

**El repaso** (`Repaso`) usa las cajas de Leitner: cada acierto a tiempo sube el ejercicio una caja (1, 3, 7 y 21 días)
y cada fallo lo devuelve a la primera. Corregir un fallo al momento no cuenta, porque aún no demuestra memoria.

**Las cuentas** usan sesión con cookie HttpOnly, contraseñas con bcrypt y protección CSRF. Sin cuenta se puede practicar
igual, pero no se guarda nada. Falta limitar los intentos de inicio de sesión antes de abrirlo al público.

| Método | Ruta | |
|---|---|---|
| GET | `/api/practica/siguiente?tema=` | El ejercicio que toca |
| POST | `/api/lectura` | Lee la molécula de una foto |
| POST | `/api/practica/{clave}/respuesta` | Corrige un dibujo (SMILES) |
| POST | `/api/practica/{clave}/solucion` | Dibujo de la solución; cuenta como fallo |
| GET | `/api/practica/progreso` | Progreso por tema (con cuenta) |
| POST | `/api/cuenta/registro`, `/entrar`, `/salir` | Cuenta y sesión |
| POST | `/api/predict` | Identifica uno de los 30 compuestos |

## El reconocimiento de 30 compuestos

Subes el dibujo 2D de una molécula (como los de Wikipedia o PubChem) y una red neuronal te dice qué compuesto es, con su
fórmula molecular y su nombre IUPAC. Todo el aprendizaje automático de esta parte está hecho en **Java** con
[DJL](https://djl.ai) (Deep Java Library) sobre PyTorch.

![El portal identifica la cafeína y explica qué letras ha leído](docs/portal.png)

- **30 compuestos**: disolventes, fármacos, neurotransmisores y biomoléculas (lista en [`datos/compuestos.csv`](datos/compuestos.csv)).
- **Dos redes** para comparar:
  - **Propia**: una CNN diseñada capa a capa y entrenada desde cero (64 × 64 px, ~550.000 pesos).
  - **ResNet18**: red preentrenada con ImageNet y ajustada a nuestros compuestos (*transfer learning*, 128 × 128 px, ~11 millones de pesos).
- **Lector de letras**: un módulo aparte que localiza y lee las letras del dibujo (O, N, H, C y subíndices),
  cuenta los oxígenos y nitrógenos y corrige a la red cuando propone una molécula que no los tiene.
- **Laboratorio**: una página del portal para ver la red por dentro, capa a capa.

![Laboratorio: las capas de la red con su tamaño y sus pesos](docs/laboratorio.png)

## Cómo funciona

```
compuestos.csv ──► DescargarCompuestos ──► compuestos_pubchem.csv   (SMILES, fórmula y nombre IUPAC de PubChem)
                                                │
                                                ▼
                                          GenerarDataset             (CDK dibuja cada molécula cientos de veces:
                                                │                     giros, fuentes, grosores, fondos, tamaños)
                                                ▼
                                            Entrenar                 (red propia o ResNet18, con parada temprana)
                                                │
                                                ▼
                                             modelo/                 (pesos + synset.txt + modelo.properties)
                                                │
                                                │      GenerarLetras ──► EntrenarLector ──► modelo_lector/
                                                │                                                │
                      ┌─────────────────────────┴──────────────────────┬─────────────────────────┘
                      ▼                                                ▼
               EvaluarPruebas                                 Backend Spring Boot
        (examen con imágenes reales,                 POST /api/predict, GET /api/compuestos,
         AnalizadorFallos + historial)                GET /api/laboratorio/arquitectura
                                                                       │
                                                                       ▼
                                                             Portal Angular (4200)
```

### El lector de letras

Lo que distingue a muchas moléculas parecidas son las letras: el fenol tiene un OH que el tolueno no tiene,
la adrenalina tiene una O más que la dopamina. A 64 px una "O" son 3 o 4 píxeles y la red se fija más en la
forma de las líneas. El lector lee las letras aparte, sobre la imagen original:

1. **Localizar** (`LocalizadorLetras`, sin red): las letras son manchas pequeñas, compactas y separadas de los
   enlaces; las líneas son largas y finas. Solo se juntan píxeles del mismo color, para separar una O roja
   pegada a su enlace negro.
2. **Separar y recortar** (`Glifos`): si una mancha mide lo que dos letras ("OH"), se parte por la columna
   con menos tinta; cada letra se normaliza a 24 × 24 px.
3. **Leer** (`LectorLetras`): una CNN pequeña entrenada con letras dibujadas por Java en 12 fuentes
   (`GenerarLetras`). En las imágenes diminutas de PubChem los átomos son cuadraditos de color: ahí manda
   el color (rojo O, azul N). Cada número pequeño a la derecha de una letra es su subíndice (CH₃, NH₂).
4. **Combinar** (`CombinadorLetras`): cada candidato de la red se multiplica por 0,05 por cada O o N que le
   sobre o le falte, y se reparten de nuevo los porcentajes.

### Medir antes de cambiar

`EvaluarPruebas` clasifica cada fallo (`AnalizadorFallos`): imagen pequeña, estilo Wikipedia, molécula casi
igual (parecido químico de CDK) o "cajón de sastre". Cada examen se apunta en `historial/examenes.csv`; con
`etiqueta=` se agrupan varios entrenamientos del mismo experimento para ver cuánto mueve el azar la nota.

**La red nunca ve imágenes descargadas al entrenar**: aprende solo con dibujos generados por
[CDK](https://cdk.github.io) a partir del SMILES de cada compuesto. Las imágenes reales de PubChem y
Wikipedia se reservan para el examen, que es la única medida fiable de cómo funciona de verdad.

Antes de entrar en la red, cada imagen pasa por el mismo preprocesado (`Preprocesado.java`), tanto al entrenar
como al predecir: fondo transparente a blanco, invertir (fondo = 0, trazos = 1), borrar grises y cuadros,
recortar al dibujo, hacerla cuadrada y reducirla al tamaño de la red.

## Estructura

```
backend/     Spring Boot 4 + Java 21 + DJL 0.33 (PyTorch, CPU) + CDK 2.10
  entrenamiento/   DescargarCompuestos, AmpliarExamen, GenerarDataset, Entrenar, EvaluarPruebas,
                   Preprocesado, Arquitecturas, ConfigModelo
  lector/          LocalizadorLetras, Glifos, GenerarLetras, EntrenarLector, LectorLetras,
                   CombinadorLetras, ProbarLocalizador, ProbarLector
  analisis/        AnalizadorFallos, Historial
  prediccion/      ClasificadorService, LectorService, CatalogoCompuestos, PrediccionController
  laboratorio/     InspectorRed, LaboratorioController
  lectura/         LectorMoleculas, Foto, Rejilla, Boceto, LecturaController
  practica/        Corrector, CatalogoEjercicios, PracticaService, Repaso, PracticaController, Dibujante
  cuenta/          SeguridadConfig, CuentaService, CuentaController
  portal/          PortalController (sirve el portal en la versión con Docker)
frontend/    Angular 22: páginas "Practicar", "Progreso", "Entrar", "Identificar" y "Laboratorio"
reconocedor/ Python: dibujos inventados, red, entrenamiento y examen de la lectura a mano
modelo_lectora/  la red que lee fórmulas a mano, lista para el servidor
datos/       compuestos.csv (lista editable, con nombres IUPAC en español)
historial/   examenes.csv: un examen por fila, con aciertos por procedencia y por tipo de fallo
pruebas/     examen con imágenes reales (se descarga; no está en el repositorio)
```

## Requisitos

- Java 21 (JDK) y la variable `JAVA_HOME` apuntando a él
- Node.js 20 o superior y Angular CLI (`npm install -g @angular/cli`)
- Conexión a internet la primera vez: Maven, PyTorch (~200 MB), ResNet18 (~45 MB), PubChem y Wikipedia

No hace falta instalar Maven: el backend trae su propio `mvnw`.

## Probarlo sin entrenar

En [Releases](https://github.com/alexpm03/QuimicAI/releases) está `modelos.zip` con la ResNet18 entrenada y el
lector de letras. Descomprímelo en la raíz del proyecto (quedan las carpetas `modelo/` y `modelo_lector/`)
y arranca el backend y el portal (pasos 6 y siguientes).

## Puesta en marcha (Windows, cmd, desde `backend\`)

Los datasets, los modelos y las imágenes de prueba no están en el repositorio: se generan así.

```bat
chcp 65001

:: 1. Datos de los compuestos desde PubChem (~40 s)
mvnw.cmd compile exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.DescargarCompuestos

:: 2. Examen con imágenes reales de PubChem y Wikipedia (~2 min)
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.AmpliarExamen

:: 3a. Red propia: dataset de 64 px y entrenamiento desde cero
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.GenerarDataset
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.Entrenar

:: 3b. O ResNet18: dataset de 128 px y transfer learning
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.GenerarDataset -Dexec.args=resnet
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.Entrenar -Dexec.args=resnet

:: 4. Lector de letras: dataset de letras (~1 min) y mini red (pocos minutos)
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.lector.GenerarLetras
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.lector.EntrenarLector

:: 5. Examen con imágenes reales (sin y con lector)
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.EvaluarPruebas
mvnw.cmd exec:java -Dexec.mainClass=com.iaimagenes.backend.entrenamiento.EvaluarPruebas -Dexec.args="lector=../modelo_lector etiqueta=con_lector"

:: 6. Backend en http://localhost:8080 (usa el lector si existe ../modelo_lector)
mvnw.cmd spring-boot:run
```

Y el portal, desde `frontend\`:

```bat
npm install
ng serve
```

Abre http://localhost:4200. El modelo que se usa es siempre el de `modelo/`; `Entrenar continuar` sigue
entrenando el guardado en lugar de empezar de cero, y `Entrenar salida=../repes/propia_1` guarda en otra
carpeta para repetir un entrenamiento sin pisar el del portal.

## Pruebas

```bash
cd backend && mvn test               # en Windows: mvnw.cmd test
cd frontend && npm test -- --watch=false
```

Las del backend cubren el corrector, el repaso, las cuentas (contra una base de datos real: H2 en tu equipo y PostgreSQL
en GitHub Actions), la lectura de fórmulas a mano con la red de verdad, la API de imágenes, la lectura segura de imágenes y la corrección con letras. Si están las carpetas
`modelo/` y `modelo_lector/`, también arrancan la aplicación entera y le pasan los dibujos de ejemplo, incluidas
varias peticiones a la vez. Comprueban que todo encaja; el acierto de la red lo mide `EvaluarPruebas`.

## Resultados y lo aprendido por el camino

Examen con 88 imágenes reales: PubChem a 300 y 100 px, y Wikipedia en español e inglés. Se quitaron a mano
las que no son fórmulas 2D planas (modelos 3D, proyecciones de Haworth, iones; ver `descartadas.txt`).
La red propia se entrenó 3 veces para medir el azar:

| Modelo | Solo la red | Con lector de letras |
|---|---|---|
| Red propia, 64 px (3 entrenamientos) | 46 / 46 / 49, media **47 (53 %)** | 62 / 68 / 69, media **66 (75 %)** |
| ResNet18 preentrenada, 128 px | **54 (61 %)** | **73 (83 %)** |

El lector cuenta bien las O y N en 85 de las 88 imágenes. Con el examen anterior de 93 imágenes, la red
propia de 96 px y 4 bloques sacaba 47 de 93 frente a los 54 de una de 64 px.

Algunas lecciones que dejó el proceso:

- **El examen sintético engaña.** Con dibujos generados la red llega al 90-96 %, pero con imágenes reales se
  queda en torno al 55 %: aprende muy bien el estilo de CDK y le cuesta con otros (*domain gap*).
- **Más capacidad no siempre es mejor.** La red de 96 px acertaba más en el examen sintético y menos en el real:
  usaba su capacidad extra para memorizar detalles del estilo de dibujo.
- **Los datos importan más que la red.** Recortar la imagen al dibujo, limpiar el fondo y pintar de blanco los
  PNG transparentes arreglaron más fallos que cualquier cambio en las capas.
- **Una red 20 veces más grande no arregla el *domain gap*.** ResNet18 preentrenada acierta más con dibujos
  grandes y de Wikipedia, pero menos con los pequeños, y en total queda casi empatada con la red propia
  (55 frente a 54 de 93), entrenando 10 veces más lento.
- **El azar también entrena.** La misma red con el mismo dataset sacó 46, 46 y 49: sin repetir, un cambio
  de 3 aciertos no demuestra nada. Una vez "comprobamos" que un filtro empeoraba la red comparando con un
  modelo que había tenido suerte.
- **Buscar qué tienen en común los fallos.** Clasificarlos mostró que la mayoría se repetían en todos los
  entrenamientos (no eran azar) y que muchos eran parejas que solo se distinguen por una letra. De ahí el lector.
- **Un módulo especializado puede más que una red más grande.** Leer las letras aparte subió 19 aciertos
  tanto a la red propia como a ResNet.
- **Mirar lo que ve la red.** `EvaluarPruebas` guarda en `pruebas/vista_red/` cada imagen tal y como entra en
  la red; casi todos los fallos se entendieron mirando ahí.

## Datos y licencias de terceros

- Fórmulas a mano: ChemPixCH (Weir y otros, 2021; Apache 2.0) y
  [DECIMER Hand-drawn molecule images](https://doi.org/10.1186/s13321-022-00620-9) (Brinkhaus y otros, 2022; CC BY 4.0).
  En el repositorio solo hay dos dibujos, para las pruebas, y uno en la captura de arriba.
- Letras manuscritas: Google Fonts (licencia OFL). No se incluyen; la red aprendió con ellas.
- Editor de moléculas: [JSME](https://jsme-editor.github.io), de Peter Ertl y Bruno Bienfait, con licencia BSD.
- Estructuras, fórmulas y nombres IUPAC: [PubChem](https://pubchem.ncbi.nlm.nih.gov) (NIH), de dominio público.
- Imágenes del examen de Wikipedia/Wikimedia Commons: en su mayoría CC BY-SA. No se incluyen en el repositorio;
  `AmpliarExamen` las descarga en local.
- Pesos de ResNet18: modelo de torchvision distribuido por el zoo de DJL; se descargan al entrenar.
