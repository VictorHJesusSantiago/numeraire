<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-README.md-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-README__PT.md-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-Actual-C60B1E?style=for-the-badge)](README_ES.md)

</div>

---

<div align="center">

```
███╗   ██╗██╗   ██╗███╗   ███╗███████╗██████╗  █████╗ ██╗██████╗ ███████╗
████╗  ██║██║   ██║████╗ ████║██╔════╝██╔══██╗██╔══██╗██║██╔══██╗██╔════╝
██╔██╗ ██║██║   ██║██╔████╔██║█████╗  ██████╔╝███████║██║██████╔╝█████╗
██║╚██╗██║██║   ██║██║╚██╔╝██║██╔══╝  ██╔══██╗██╔══██║██║██╔══██╗██╔══╝
██║ ╚████║╚██████╔╝██║ ╚═╝ ██║███████╗██║  ██║██║  ██║██║██║  ██║███████╗
╚═╝  ╚═══╝ ╚═════╝ ╚═╝     ╚═╝╚══════╝╚═╝  ╚═╝╚═╝  ╚═╝╚═╝╚═╝  ╚═╝╚══════╝
   Una plataforma bancaria esencial: libro mayor de partida doble, rieles
        de pago brasileños e internacionales, construida desde cero
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![JUnit](https://img.shields.io/badge/Pruebas-JUnit%205.12.2-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![TypeScript](https://img.shields.io/badge/TypeScript-Node%20≥22.6-3178C6?style=for-the-badge&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Node](https://img.shields.io/badge/Ejecutor-node%20--test-339933?style=for-the-badge&logo=nodedotjs&logoColor=white)](https://nodejs.org/)
[![JavaScript](https://img.shields.io/badge/Navegador-Vanilla%20JS%20ESM-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)](https://developer.mozilla.org/)
[![License](https://img.shields.io/badge/Licencia-Educativa-8B5CF6?style=for-the-badge)]()
[![Status](https://img.shields.io/badge/Estado-En%20Desarrollo%20Activo-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **Un libro mayor de partida doble y los rieles de pago a su alrededor, sin framework y sin infraestructura.**
> Sin Spring, sin ORM, sin base de datos, sin broker, sin contenedor: la aritmética es el producto.

<br/>

![Files](https://img.shields.io/badge/Archivos-286-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Pruebas-1%2C126-10B981?style=flat-square)
![Java Modules](https://img.shields.io/badge/Módulos%20Java-17-ED8B00?style=flat-square)
![Languages](https://img.shields.io/badge/Lenguajes-Java%20%7C%20TypeScript%20%7C%20JavaScript-6A1B9A?style=flat-square)
![Currencies](https://img.shields.io/badge/Monedas-34-FF6B35?style=flat-square)

</div>

---

## 📑 Tabla de Contenidos

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ Sistema**
- [Visión General](#-visión-general)
- [Arquitectura del Sistema](#-arquitectura-del-sistema)
- [Stack Tecnológico](#-stack-tecnológico)
- [Patrones de Diseño](#-patrones-de-diseño-aplicados)
- [Estructura del Proyecto](#-estructura-del-proyecto)

**📦 Módulos**
- [Módulos del Sistema](#-módulos-del-sistema)
- [numeraire-common](#-numeraire-common--dinero-documentos-tiempo)
- [numeraire-ledger](#-numeraire-ledger--el-libro-de-partida-doble)
- [numeraire-accounts](#-numeraire-accounts--saldos-bloqueos-autorización)
- [numeraire-pix](#-numeraire-pix--claves-brcode-motivos-de-rechazo)
- [numeraire-boleto](#-numeraire-boleto--código-de-barras-línea-digitable-cnab)
- [numeraire-cards](#-numeraire-cards--luhn-detección-de-marca-iso-8583)
- [numeraire-lending](#-numeraire-lending--price-sac-cet-iof)
- [numeraire-swift--numeraire-iso20022](#-numeraire-swift--numeraire-iso20022--mt-e-iso-20022)
- [numeraire-compliance--numeraire-regulatory](#-numeraire-compliance--numeraire-regulatory--cribado-y-capital)
- [services-ts](#-services-ts--la-capa-de-servicios)
- [web-js](#-web-js--banca-por-internet-sin-framework)

</td>
<td valign="top" width="50%">

**💼 Negocio**
- [Reglas de Negocio](#-reglas-de-negocio)
- [Requisitos Funcionales](#-requisitos-funcionales)
- [Requisitos No Funcionales](#-requisitos-no-funcionales)

**📐 Diseño**
- [Modelo de Datos](#-modelo-de-datos)
- [Flujos del Sistema](#-flujos-del-sistema)
- [Secuencia de Pago Pix](#secuencia-de-pago-pix)
- [Ciclo de Vida del Boleto](#ciclo-de-vida-del-boleto)
- [Flujo de Asiento en Partida Doble](#flujo-de-asiento-en-partida-doble)
- [Autorización a Liquidación de Tarjeta](#autorización-a-liquidación-de-tarjeta)
- [Cálculo de CET / Amortización](#cálculo-de-cet--amortización)

**🔐 Seguridad & Operaciones**
- [Seguridad](#-seguridad)
- [Instalación & Ejecución](#-instalación--ejecución)
- [Pruebas Automatizadas](#-pruebas-automatizadas)
- [Métricas & Monitoreo](#-métricas--monitoreo)
- [Limitaciones Conocidas](#-limitaciones-conocidas)

</td>
</tr>
</table>

---

</details>

## 🌟 Visión General

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

**Numéraire** es la palabra del economista para la unidad en que se expresa todo otro valor: para
eso sirve un libro mayor, y de ahí viene el nombre de este proyecto. Numeraire es una plataforma
bancaria esencial construida desde cero: un libro mayor de partida doble, rieles de pago brasileños
(Pix, boleto, CNAB 240, SPB), rieles internacionales (SWIFT MT, ISO 20022, SEPA, ACH, Fedwire),
emisión de tarjetas (Luhn, detección de marca, ISO 8583), crédito (amortización Price/SAC, el CET,
IOF), cumplimiento (cribado de sanciones, coincidencia de nombres) y capital regulatorio (Basilea
III, IFRS 9), todo asentado sobre la aritmética subyacente: dinero como entero de unidades menores,
calendarios de feriados, convenciones de conteo de días y dígitos de control.

El proyecto lleva deliberadamente **ningún framework y ninguna infraestructura**: sin Spring, sin
ORM, sin base de datos, sin message broker, sin contenedor, sin bundler. El tipo de dinero, los
identificadores, los dígitos de control, el calendario de feriados, el libro mayor, el CRC, el
codificador EMV, el códec ISO 8583 y el lector de XML están todos implementados en este
repositorio, porque son lo que se está construyendo. Necesita un JDK y Node, y nada más: ningún
acceso a red más allá de obtener el artefacto JUnit, y las páginas del navegador se abren
directamente desde el sistema de archivos como módulos ES sin paso de build.

El código abarca tres lenguajes con una división de trabajo deliberada: **Java** (17 módulos Maven,
843 pruebas) lleva la lógica de dominio que debe ser demostrablemente correcta: el invariante del
libro mayor, los esquemas de dígito de control, los códecs de mensaje. **TypeScript** (`services-ts`,
235 pruebas) es la capa de servicios que estaría detrás de un API gateway: un enrutador, firma de
webhooks, consentimiento Open Finance, generación de remesas CNAB. **JavaScript** (`web-js`, 48
pruebas) es la capa de navegador: banca por internet y una consola de operaciones, escritas como
módulos ES puros sin framework y sin paso de build. Nada aquí es un stub: `ROADMAP.md` declara
llanamente que todo elemento en la lista de lo construido está implementado y probado, y nombra con
precisión lo que está ausente por diseño (persistencia, una red, material criptográfico real,
certificación) y no por omisión.

### 🎯 Objetivos del Sistema

| Objetivo | Descripción |
|-----------|-------------|
| 📒 **Un libro mayor que no puede mentir** | `JournalEntry` no puede construirse desbalanceado: el invariante se impone en el constructor, no se reconcilia después |
| 💰 **Dinero exacto, siempre** | `Money` es un `long` de unidades menores y una `CurrencyUnit`, nunca un `double` o `BigDecimal`, con 34 monedas de escala fija |
| 🇧🇷 **Rieles brasileños correctos** | Claves Pix, el BR Code y su CRC, los dos esquemas de dígito de control del boleto, y el vuelco del factor de vencimiento en 2025, todos modelados con precisión |
| 🌍 **Rieles internacionales correctos** | SWIFT MT con sus montos en coma decimal, XML ISO 20022, débito directo SEPA, ACH/NACHA, y traducción MT⇄ISO 20022 con pérdida que informa lo que descarta |
| 💳 **Emisión de tarjetas que resiste redes reales** | Luhn, detección de marca con los rangos brasileños verificados antes que los de Visa, bitmaps ISO 8583, y dos formatos de campo privado irreconciliables (TLV de Mastercard, posicional de Visa) |
| 📈 **Matemática de crédito que cierra en cero** | Amortización Price y SAC cuya última cuota absorbe el redondeo, el CET resuelto por bisección, e IOF con tope de 365 días |
| 🛡️ **Cumplimiento y capital** | Cribado de sanciones combinando tres métricas de cadena por su máximo, colchones de Basilea III, y pérdida crediticia esperada IFRS 9 que se compone en vez de multiplicarse |
| 🧪 **Todo algoritmo verificado contra algo que no es él mismo** | Pruebas de propiedad sobre miles de casos aleatorios, y parsers que verifican los propios trailers y totales de control de un mensaje en vez de confiar en ellos |
| 🖥️ **Una superficie usable sin framework** | Una capa de servicios TypeScript y una UI de navegador en JavaScript puro, ambas ligeras en dependencias y probadas con el `--test` nativo de Node |

---

</details>

## 🏗️ Arquitectura del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Diagrama de Módulos

```mermaid
flowchart TB
    subgraph FOUND["🧱  FUNDACIÓN"]
        direction LR
        COMMON["numeraire-common\n─────────────\nMoney · CurrencyUnit\nCPF/CNPJ · IBAN/BIC/ABA\nULID · calendarios\nconvenciones de conteo de días"]
    end

    subgraph CORE["🏛️  LIBRO MAYOR & CUENTAS"]
        direction LR
        LEDGER["numeraire-ledger\n─────────────\nJournalEntry · Posting\nTrialBalance\nStatementLine"]
        ACCOUNTS["numeraire-accounts\n─────────────\nBankAccount · Hold\nAuthorisation\nDeclineReason"]
    end

    subgraph BR["🇧🇷  RIELES BRASILEÑOS"]
        direction LR
        PIX["numeraire-pix\n─────────────\nPixKey · BrCode\nRejectionReason\nDICT · Cobrança"]
        BOLETO["numeraire-boleto\n─────────────\nBarcode · LinhaDigitavel\nDueDateFactor"]
        SPB["numeraire-spb\n─────────────\nSettlementWindow\nSpecialReturn"]
    end

    subgraph INTL["🌍  RIELES INTERNACIONALES"]
        direction LR
        SWIFT["numeraire-swift\n─────────────\nMT103 · MT202 · MT940"]
        ISO20["numeraire-iso20022\n─────────────\npacs/camt/pain\nMtTranslator"]
        SEPA["numeraire-sepa\n─────────────\nMandate · R-Transaction"]
        ACH["numeraire-ach\n─────────────\nNachaFile · Fedwire"]
    end

    subgraph PRODUCTS["💳  PRODUCTOS"]
        direction LR
        CARDS["numeraire-cards\n─────────────\nPan · Iso8583Message\nDispute · CardLifecycle"]
        LENDING["numeraire-lending\n─────────────\nAmortizationSchedule\nCET · Iof"]
        FX["numeraire-fx\n─────────────\nFxQuote · CrossRate\nForwardPoints"]
    end

    subgraph GOV["⚖️  RIESGO & GOBERNANZA"]
        direction LR
        TREASURY["numeraire-treasury\n─────────────\nLiquidityLadder\nNostroReconciliation"]
        COMPLIANCE["numeraire-compliance\n─────────────\nSanctionsScreening\nStructuring · Velocity"]
        REGULATORY["numeraire-regulatory\n─────────────\nCapitalAdequacy\nExpectedCreditLoss"]
    end

    subgraph APP["🖥️  DEMOSTRACIÓN"]
        DEMO["numeraire-app\n─────────────\nDemo · Main\nrecorrido narrado en CLI"]
    end

    subgraph SVC["⚙️  SERVICIOS (TypeScript)"]
        direction LR
        KERNEL["packages/kernel\n─────────────\nMoney como bigint"]
        BFF["services/bff + http\n─────────────\nenrutador · verificación de propiedad"]
        WEBHOOKS["services/webhooks\n─────────────\nHMAC · política de reintentos"]
        OF["services/openfinance\n─────────────\nconsentimiento · FAPI"]
        CNABTS["services/cnab\n─────────────\nremesa · 5 bancos"]
        STMT["services/statements\n─────────────\nOFX · CSV"]
    end

    subgraph WEB["🌐  WEB (JavaScript, sin framework)"]
        direction LR
        MONEYIN["money-input.js\n─────────────\ncentavos al escribir"]
        PIXKEY["pix-key.js"]
        STATEMENT["statement.js\n─────────────\nsaldo regresivo"]
        APPROVAL["approval.js\n─────────────\nmaker-checker"]
    end

    COMMON --> LEDGER & ACCOUNTS & PIX & BOLETO & CARDS & LENDING & FX & SWIFT & ISO20 & SEPA & ACH
    LEDGER --> ACCOUNTS
    ACCOUNTS --> PIX & CARDS
    PIX --> SPB
    SWIFT <--> ISO20
    LEDGER & ACCOUNTS & PIX & BOLETO & CARDS & LENDING & FX & SWIFT & ISO20 & SEPA & ACH & TREASURY & COMPLIANCE & REGULATORY --> DEMO
    KERNEL --> BFF & WEBHOOKS & OF & CNABTS & STMT
    BFF --> MONEYIN & PIXKEY & STATEMENT & APPROVAL

    style FOUND fill:#1e3a5f,color:#fff,stroke:#4a90d9
    style CORE fill:#1a3a1a,color:#fff,stroke:#4caf50
    style BR fill:#3a1a1a,color:#fff,stroke:#e57373
    style INTL fill:#3a2a1a,color:#fff,stroke:#ffb74d
    style PRODUCTS fill:#2a1a3a,color:#fff,stroke:#ce93d8
    style GOV fill:#1a3a1a,color:#fff,stroke:#4caf50
    style APP fill:#1e3a5f,color:#fff,stroke:#4a90d9
    style SVC fill:#3a1a1a,color:#fff,stroke:#e57373
    style WEB fill:#3a2a1a,color:#fff,stroke:#ffb74d
```

### Capas de la Arquitectura

```mermaid
flowchart LR
    subgraph L1["🧱 Fundación"]
        A1["Money · Documents"]
        A2["Calendarios · Conteo de días"]
    end
    subgraph L2["🏛️ Núcleo de Dominio"]
        B1["Ledger · Accounts"]
        B2["Rieles · Productos"]
    end
    subgraph L3["⚙️ Capa de Servicios"]
        C1["Kernel TypeScript"]
        C2["BFF · webhooks · CNAB"]
    end
    subgraph L4["🌐 Presentación"]
        D1["Páginas JS puro"]
        D2["Sin framework, sin build"]
    end

    L1 --> L2 --> L3 --> L4

    style L1 fill:#1565C0,color:#fff
    style L2 fill:#2E7D32,color:#fff
    style L3 fill:#6A1B9A,color:#fff
    style L4 fill:#BF360C,color:#fff
```

---

</details>

## 🛠️ Stack Tecnológico

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

<table>
<tr><th>Capa</th><th>Tecnología</th><th>Versión</th><th>Propósito</th></tr>
<tr><td rowspan="4">Núcleo Java</td><td>Java</td><td>21</td><td>Nivel de lenguaje (<code>maven.compiler.release</code> en <code>pom.xml</code>)</td></tr>
<tr><td>Maven</td><td><code>pom</code> multi-módulo</td><td>Build y gestión de dependencias entre 17 módulos</td></tr>
<tr><td>JUnit Jupiter</td><td>5.12.2</td><td>Framework de pruebas para las 843 pruebas Java</td></tr>
<tr><td>maven-surefire-plugin</td><td>3.5.3</td><td>Ejecución de pruebas</td></tr>
<tr><td rowspan="3">Capa de servicios</td><td>TypeScript</td><td>Node ≥ 22.6</td><td>Implementaciones de servicio en <code>services-ts/</code></td></tr>
<tr><td>Ejecutor de pruebas de Node</td><td><code>node --test</code></td><td>Ejecución de pruebas nativa, sin Jest/Mocha</td></tr>
<tr><td>Type stripping de Node</td><td>nativo</td><td>Ejecuta <code>.ts</code> directamente, sin paso de compilación para las pruebas</td></tr>
<tr><td rowspan="2">Capa de navegador</td><td>JavaScript (ESM)</td><td>ES2022+</td><td><code>web-js/src</code>, cargado vía <code>&lt;script type="module"&gt;</code></td></tr>
<tr><td>Sin bundler</td><td>—</td><td><code>index.html</code> y <code>admin.html</code> se abren directamente desde el sistema de archivos</td></tr>
<tr><td rowspan="2">Empaquetado</td><td>maven-jar-plugin</td><td>3.4.1</td><td>Construye <code>numeraire-app</code> como un jar ejecutable</td></tr>
<tr><td>groupId</td><td><code>com.numeraire</code></td><td>Coordenadas del artefacto, padre <code>numeraire-parent:1.0.0</code></td></tr>
</table>

> **Nota.** No hay base de datos, ORM, message broker, runtime de contenedor, servidor HTTP
> vinculado a un puerto, ni framework de inyección de dependencias en ningún lugar de este
> repositorio. Es una decisión de diseño registrada en `ROADMAP.md`, no un descuido: el propósito
> del proyecto es la aritmética de dominio, no la infraestructura que un despliegue en producción
> eventualmente necesitaría a su alrededor.

---

</details>

## 🎨 Patrones de Diseño Aplicados

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| Patrón | Dónde | Justificación |
|---------|-------|-----------|
| Builder | `JournalEntry.Builder` (`numeraire-ledger`) | Ensambla los asientos incrementalmente y valida el invariante de balance una sola vez en `build()`, en vez de en cada mutación |
| Objeto de valor inmutable | `Money`, `Iban`, `EntryId`, `DueDateFactor` | Records y campos `final`; un monto o un identificador con dígito de control que pudiera mutar tras construirse es una fuente de desvío |
| Fábrica estática con validación | `Iban.of`, `Money.of`, `Cpf.of` | Construcción y validación son un solo paso: un IBAN o CPF inválido no puede existir como objeto |
| Enum con comportamiento | `RejectionReason` (`numeraire-pix`), `ResponseCode` (`numeraire-cards`) | Cada constante lleva su propia etapa, culpable, capacidad de reintento y mensaje al cliente, en vez de una tabla de consulta al lado de un código aislado |
| Strategy | `CheckDigitScheme` → `Modulo10Scheme`, `Modulo11Scheme` (`numeraire-accounts`); `DayCountConvention` → `Actual360`, `Business252`, etc. | Algoritmos por banco y por contrato son implementaciones intercambiables de una interfaz, no cadenas de `if` sobre un código de banco |
| Traductor / capa anticorrupción | `MtTranslator` (`numeraire-iso20022`) | Convierte entre SWIFT MT e ISO 20022 y *devuelve lo que pierde* en vez de truncar un campo silenciosamente |
| Parsing XML con fallo rápido | `XmlParser` (`numeraire-iso20022`) | Rechaza entidades externas y entrada malformada en el momento del parseo, en vez de producir un objeto de mensaje parcialmente poblado |
| Verificación basada en propiedades | Pruebas de entrada aleatoria en `numeraire-ledger`, `numeraire-lending`, `numeraire-fx` | Los invariantes (balance en cero, ninguna unidad menor perdida, ningún arbitraje) se verifican sobre miles de casos generados, no un puñado de ejemplos |
| Despacho dirigido por tabla | `Iso8583Spec`, `Schemas` (verificador de esquema ISO 20022) | Las definiciones de campo y reglas de mensaje viven como datos, así que un nuevo campo o tipo de mensaje es una fila de tabla, no una nueva rama |

---

</details>

## 📁 Estructura del Proyecto

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

```
numeraire/
├── 📄 pom.xml                          # POM padre de Maven, declara los 17 módulos Java
├── 📄 ROADMAP.md                       # qué está construido, qué no, y por qué
├── 📄 README.md / README_PT.md / README_ES.md
│
├── 📂 core-java/                       # Java 21, Maven, 843 pruebas
│   ├── 📂 numeraire-common/            # Money, monedas, documentos, identificadores, calendarios, conteo de días
│   ├── 📂 numeraire-ledger/            # cuentas, asientos, entradas, saldos, balance de comprobación, extractos
│   ├── 📂 numeraire-accounts/          # cuentas de depósito, numeración, estado, bloqueos, límites, autorización
│   ├── 📂 numeraire-pix/               # claves, id de extremo a extremo, TLV, BR Code, DICT, Cobrança, Saque/Troco
│   ├── 📂 numeraire-boleto/            # código de barras de 44 dígitos, línea digitable, factor de vencimiento, registro
│   ├── 📂 numeraire-cards/             # PAN/Luhn, detección de marca, ISO 8583, disputas, ciclo de vida
│   ├── 📂 numeraire-lending/           # tasas, amortización Price/SAC, liquidación anticipada, CET, IOF
│   ├── 📂 numeraire-fx/                # pares, cotizaciones a dos lados, spreads, cruzadas, forwards, Herstatt
│   ├── 📂 numeraire-swift/             # estructura de bloques MT, MT103, MT202 con cobertura, MT940/MT942
│   ├── 📂 numeraire-iso20022/          # lector de XML seguro, pacs/camt/pain, traducción MT, verificador de esquema
│   ├── 📂 numeraire-spb/               # ventana de liquidación STR, devolución especial de Pix
│   ├── 📂 numeraire-sepa/              # mandato de débito directo, tipos de secuencia, R-transactions
│   ├── 📂 numeraire-ach/               # archivo NACHA, bloqueo, totales de hash, códigos de devolución, Fedwire
│   ├── 📂 numeraire-treasury/          # escalera de liquidez, requisito de reservas, reconciliación nostro
│   ├── 📂 numeraire-compliance/        # coincidencia de nombres, cribado de sanciones, structuring, velocity
│   ├── 📂 numeraire-regulatory/        # capital/apalancamiento Basilea III, IFRS 9, LCR, NSFR, riesgo operacional
│   └── 📂 numeraire-app/               # Demo.java, Main.java: la demostración narrada en línea de comandos
│
├── 📂 services-ts/                     # TypeScript en Node ≥ 22.6, 235 pruebas, sin paso de build
│   ├── 📄 package.json                 # "test": node --test sobre packages/*/tests y services/*/tests
│   ├── 📂 packages/
│   │   ├── 📂 kernel/                  # Money como bigint en unidades menores, tabla de monedas, formato de cable
│   │   └── 📂 http/                    # router.ts — enrutamiento ordenado por especificidad, sin filtrar errores
│   └── 📂 services/
│       ├── 📂 bff/                     # api.ts — verificación de propiedad por solicitud
│       ├── 📂 webhooks/                # signature.ts, delivery.ts — HMAC, política de reintentos
│       ├── 📂 openfinance/             # consent.ts, resources.ts, fapi.ts
│       ├── 📂 cnab/                    # record.ts, remittance.ts, occurrence.ts, banks/ (5 dialectos)
│       ├── 📂 statements/              # ofx.ts, csv.ts
│       └── 📂 notifications/           # notify.ts
│
├── 📂 web-js/                          # módulos ES puros, 48 pruebas, sin framework, sin bundler
│   ├── 📄 package.json                 # "test": node --test tests/*.test.js
│   ├── 📄 index.html                   # página de banca por internet
│   ├── 📄 admin.html                   # consola de operaciones, aprobación maker-checker
│   ├── 📂 src/                         # money-input.js, pix-key.js, statement.js, approval.js
│   └── 📂 tests/                       # money-input.test.js, statement.test.js, approval.test.js
│
└── (este archivo)                      # README.md — primario; README_PT.md, README_ES.md — traducciones
```

---

</details>

## 📦 Módulos del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### 🏦 numeraire-common — dinero, documentos, tiempo

La base de la que depende cada otro módulo Java. `Money` (`core-java/numeraire-common/src/main/java/com/numeraire/common/money/Money.java`)
es un `long` de unidades menores emparejado con una `CurrencyUnit`; `Currencies` fija la escala de
unidad menor para 34 monedas en vez de leerla de las tablas de locale de la JVM, porque un `100`
almacenado significa cien yenes y un real, una diferencia de cien veces que una lectura dependiente
de locale erraría silenciosamente. `document/` contiene `Cpf`, `Cnpj`, `Iban`, `Bic`,
`AbaRoutingNumber`; `time/` contiene cuatro calendarios comerciales y seis convenciones de conteo
de días, incluyendo `Business252` (BUS/252, la convención brasileña).

| Responsabilidad | Clase | Notas |
|---|---|---|
| Dinero exacto | `Money` | Rechaza operaciones con pérdida; `Money.of("10.005", BRL)` lanza excepción en vez de redondear silenciosamente |
| Tabla de escala de monedas | `Currencies` | 34 monedas, dígitos de unidad menor fijos (JPY: 0, KWD: 3, CLF: 4) |
| Validación de IBAN | `document/Iban` | Verificación ISO 7064 mod-97-10, tabla de longitud por país, `assemble()` calcula los dígitos de control |
| Documentos fiscales brasileños | `document/Cpf`, `document/Cnpj` | Dígitos de control módulo-11 |
| Calendarios comerciales | `time/BusinessCalendar`, `time/Easter` | Pascua calculada a lo largo de cuatro siglos; alimenta las tablas de feriados |
| Convenciones de conteo de días | `time/Actual360`, `Actual365Fixed`, `ActualActualIsda`, `Business252`, `Thirty360`, `ThirtyE360` | Seis convenciones, seleccionadas por tipo de contrato |

---

### 📒 numeraire-ledger — el libro de partida doble

`JournalEntry` (`core-java/numeraire-ledger/src/main/java/com/numeraire/ledger/JournalEntry.java`)
no puede construirse desbalanceado: su método estático privado `validated()` suma las unidades
menores con signo por `CurrencyUnit` y lanza `UnbalancedEntryException` nombrando la moneda exacta
y la diferencia exacta si el neto de alguna moneda es distinto de cero. Cada moneda se balancea
independientemente, así que un asiento de cambio con reales de un lado y dólares del otro es
representable. El libro es de solo inserción: `reversal()` construye un nuevo asiento con cada
posting invertido, en vez de mutar o borrar el original, y los saldos se derivan de `TrialBalance`,
no se almacenan junto a los asientos.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Construcción de asiento balanceado | `JournalEntry.Builder` | Valida una sola vez, en `build()`; 27 pruebas |
| Verificación de balance por moneda | `JournalEntry.validated()` | `Math.addExact` protege contra desbordamiento silencioso |
| Reversión, no eliminación | `JournalEntry.reversal(valueDate, reason)` | Deriva una referencia nueva para que una instrucción de reversión reentregada sea idempotente |
| Consolidación e informes | `TrialBalance`, `ChartOfAccounts`, `AccountCode` | Saldos por fecha valor, consolidación por prefijo de código de cuenta |
| Vista de cara al cliente | `StatementLine` | Lo que un extracto renderiza a partir de los asientos de solo inserción |

---

### 💼 numeraire-accounts — saldos, bloqueos, autorización

Donde saldo y *saldo disponible* divergen: la diferencia entre "tengo el dinero" y "la tarjeta fue
rechazada". `Hold` (`core-java/numeraire-accounts/src/main/java/com/numeraire/accounts/Hold.java`)
modela bloqueos de autorización de tarjeta (expiran a los 7 días) y bloqueos judiciales (nunca
expiran, no pueden recibir plazo) como casos distintos. `AccountStatus` implementa bloqueo
asimétrico: una cuenta congelada por orden judicial deja de pagar pero sigue recibiendo.
`CheckDigitScheme` (interfaz) tiene dos implementaciones, `Modulo10Scheme` y `Modulo11Scheme`,
seleccionadas por banco.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Saldo disponible | `BankAccount` | Saldo menos la suma de los bloqueos activos |
| Ciclo de vida del bloqueo | `Hold`, `HoldReason` | Bloqueos de tarjeta expiran; bloqueos judiciales no; los bloqueos se liberan íntegramente, nunca parcialmente |
| Bloqueo asimétrico | `AccountStatus` | Una cuenta congelada sigue recibiendo mientras los pagos se detienen |
| Decisión de débito | `DebitDecision`, `DeclineReason` | Distingue saldo insuficiente de fondos bloqueados |
| Dígitos de control por banco | `CheckDigitScheme`, `Modulo10Scheme`, `Modulo11Scheme` | 23 pruebas, incluyendo cobertura exhaustiva de error de un dígito y transposición sobre 2.000 cuentas |

---

### 🔑 numeraire-pix — claves, BR Code, motivos de rechazo

El módulo más grande por número de pruebas (82 pruebas). `RejectionReason` (`core-java/numeraire-pix/src/main/java/com/numeraire/pix/RejectionReason.java`)
modela 29 códigos derivados de ISO 20022, cada uno con un `Stage` (`BEFORE_SETTLEMENT`,
`AFTER_SETTLEMENT`, `UNCERTAIN`), un `Fault` (de quién es la responsabilidad) y si admite reintento:
`AC06` (cuenta bloqueada) es el ejemplo más claro: falla *después* de la liquidación, así que el
dinero ya se movió y se debe una devolución, lo que `requiresReturn()` y `customerMessage()`
codifican explícitamente en vez de reportar un fallo genérico. `BrCode` construye el payload
tag-length-value EMV con `br.gov.bcb.pix`, y `Crc16` calcula CRC-16/CCITT-FALSE sobre la propia
etiqueta y longitud del código.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Normalización de clave | `PixKey`, `PixKeyType` | Cinco tipos de clave, normalizados para que la entrada escrita compare igual al directorio |
| Payload BR Code / QR | `BrCode`, `Tlv`, `ParsedBrCode` | TLV EMV con la plantilla de cuenta de comerciante `br.gov.bcb.pix` |
| Checksum | `Crc16` | CRC-16/CCITT-FALSE, verificado contra el valor de control publicado `0x29B1` |
| Idempotencia | `EndToEndId` | La propia clave de idempotencia del SPI; probado generando 50.000 en un minuto, todos distintos |
| Semántica de rechazo | `RejectionReason` | 29 códigos; `requiresReturn()`, `isRetriable()`, `mayHaveDebitedPayer()`, `customerMessage()` |
| Directorio | `dict/Directory`, `dict/KeyClaim` | Reclamos de propiedad y portabilidad, resueltos por ventanas de silencio |
| Recurrente / programado | `charge/PixCharge`, `schedule/ScheduledPix`, `withdrawal/PixWithdrawal` | Multa/interés de Cobrança, programación de Pix Automático, límites diurno/nocturno de Saque/Troco |

---

### 🧾 numeraire-boleto — código de barras, línea digitable, vuelco del factor

`DueDateFactor` (`core-java/numeraire-boleto/src/main/java/com/numeraire/boleto/DueDateFactor.java`)
es la pieza central del módulo: un conteo de días de cuatro dígitos desde la época del 7 de octubre
de 1997, rango válido 1000–9999, que **volcó de 9999 a 1000 el 22 de febrero de 2025** en vez de a
cero (cero significa "sin fecha de vencimiento"). `of(LocalDate)` recorre los ciclos como exige la
especificación; calcular ingenuamente `época + factor` sin considerar el ciclo lee cada boleto
emitido tras el vuelco como vencido hace veinticinco años. `Barcode` calcula el dígito de control
módulo-11 sobre el código de barras de 44 dígitos; `LinhaDigitavel` calcula tres dígitos módulo-10
separados sobre la línea digitable de 47 dígitos: dos esquemas de dígito de control distintos en un
solo documento.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Codificación de fecha de vencimiento | `DueDateFactor` | Anclas verificadas: 1000 = 3 jul 2000, 9999 = 21 feb 2025, ciclo = 9000 días |
| Dígito de control del código de barras | `Barcode` | Módulo-11 sobre el código de barras de 44 dígitos |
| Dígitos de control de la línea digitable | `LinhaDigitavel`, `CheckDigits` | Tres dígitos módulo-10 en la representación de 47 dígitos |
| Registro | `Registration` | Flujo de boleto registrado |
| Dónde puede pagarse | `Payability` | Regla de pagabilidad, resuelta desde el estado de registro |

---

### 💳 numeraire-cards — Luhn, detección de marca, ISO 8583

137 pruebas, el módulo Java más grande. `CardScheme` verifica los rangos numéricos de Elo **antes**
que los de Visa, porque los rangos de Elo son un subconjunto de los de Visa y "empieza con 4
significa Visa" desenruta una tarjeta Elo doméstica. `iso8583/Iso8583Message` e `Iso8583Spec`
implementan el bitmap numerado desde el bit más significativo del primer byte, campos con prefijo
de longitud LLVAR/LLLVAR, y un bitmap secundario que aparece automáticamente cuando se puebla el
campo 64 o superior. `network/MastercardPds` (tag-length-value) y `network/VisaPrivateFields`
(posicional) modelan los campos 48/62/63 como dos formatos genuinamente diferentes que ninguna
configuración compartida reconcilia: el TLV de Mastercard sobrevive a un subelemento desconocido y
muere con longitud incorrecta; el campo posicional de Visa hace lo opuesto.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Validación de PAN | `Pan` | Luhn contra los propios números de prueba publicados por las marcas, y todo error de un solo dígito |
| Detección de marca | `CardScheme` | Elo verificada antes que Visa; los rangos no son disjuntos |
| Estructura del mensaje | `iso8583/Iso8583Message`, `Iso8583Spec`, `FieldDefinition`, `FieldType`, `LengthType` | Bitmap, LLVAR/LLLVAR, bitmap secundario sobre el campo 64 |
| Semántica de respuesta | `iso8583/ResponseCode`, `PosEntryMode`, `ProcessingCode`, `MerchantCategory` | Cuatro disposiciones de respuesta; el fallback de modo de entrada no transfiere responsabilidad |
| Campos privados de red | `iso8583/network/MastercardPds`, `iso8583/network/VisaPrivateFields` | TLV vs. posicional: dos tipos, porque ninguno puede interpretar al otro |
| Disputas | `dispute/Dispute`, `dispute/ChargebackReason`, `dispute/Authentication` | Transferencia de responsabilidad 3-D Secure, códigos de motivo de contracargo, plazos del ciclo de disputa |
| Ciclo de vida | `issuing/CardLifecycle`, `issuing/CardTransaction` | Autorización, compensación y liquidación modeladas como tres eventos separados |

---

### 📈 numeraire-lending — Price, SAC, CET, IOF

`AmortizationSchedule` implementa tanto el método Price (cuota constante) como el SAC (amortización
constante); la **última cuota absorbe el redondeo acumulado** para que el saldo pendiente cierre en
exactamente cero en vez de un residuo de unos centavos que bloquea la liberación de un gravamen.
`TotalCost` calcula el CET (Costo Efectivo Total) como una tasa interna de retorno sobre el flujo de
caja real, resuelta por bisección en vez de sumar comisiones a la tasa nominal (lo que subestima el
costo, ya que una comisión cobrada por adelantado se financia efectivamente durante todo el plazo
del préstamo). `Iof` cobra el componente diario por cuota pendiente, con tope de 365 días.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Conversión de tasa | `InterestRate` | Conversión efectiva/nominal |
| Amortización | `AmortizationSchedule`, `Instalment` | Price y SAC; 3.000 préstamos aleatorios deben cerrar en exactamente cero |
| Costo efectivo | `TotalCost` | CET por bisección; un flujo sin comisiones debe devolver exactamente la tasa contractual |
| Impuesto | `Iof` | Componente diario con tope de 365 días: omitir el tope sobrecarga cualquier préstamo de más de un año |
| Salida anticipada | `Restructuring` | Liquidación anticipada con descuento de intereses |
| Mora | `Delinquency` | Medida desde la cuota impaga más antigua |

---

### 🌍 numeraire-swift & numeraire-iso20022 — MT e ISO 20022

`SwiftAmount` (`numeraire-swift`) impone el separador decimal en coma que los montos SWIFT MT
siempre usan, sin separador de miles. `Mt940`/`Mt942` verifican que el saldo final de un extracto
sea igual al saldo inicial más cada línea **en el momento del parseo**, rechazando uno que no
cuadre en vez de dejar que una reconciliación posterior atribuya la discrepancia a la factura
equivocada. `MtTranslator` (`numeraire-iso20022`) convierte entre MT e ISO 20022 para cuatro de las
once equivalencias declaradas (pacs.008⇄MT103, pacs.009⇄MT202 con cobertura, camt.053⇄MT940,
camt.052⇄MT942) y **devuelve lo que pierde**: un campo 59 de MT tiene cuatro líneas de 35
caracteres, y un nombre de beneficiario de 140 caracteres no cabe una vez restada la línea de
cuenta. `xml/XmlParser` rechaza entidades externas.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Estructura de bloques MT | `MtMessage`, `Trailer` | Estructura de cinco bloques, campos repetidos |
| Tipos de mensaje MT | `Mt103`, `Mt202`, `Mt940`, `Mt942` | MT202 no lleva cliente; el pago de cobertura sí y necesita la referencia de enlace |
| Formato de monto | `SwiftAmount` | Decimal en coma, sin separador de miles, coma final obligatoria |
| Mensajes ISO 20022 | `Pacs008`, `Pacs002`, `Pacs004`, `Pacs009`, `Pain001`, `Camt052`, `Camt053`, `Camt054`, `Camt056`, `Camt029` | 9+ clases de mensaje; la suma de control de `Pain001` se calcula desde las transacciones, no se acepta tal cual |
| MT ⇄ ISO 20022 | `MtTranslator` | 4 de 11 equivalencias declaradas implementadas; reporta lo que se pierde, no trunca silenciosamente |
| XML seguro | `xml/XmlParser`, `xml/XmlElement` | Rechaza entidades externas (XXE) |
| Validación de esquema | `schema/Schema`, `schema/Schemas` | Reporta toda violación, no solo la primera |

---

### 🛡️ numeraire-compliance & numeraire-regulatory — cribado y capital

`SanctionsScreening` combina similitud Jaro-Winkler, coincidencia de tokens y distancia de edición
por su **máximo**, no por su promedio: porque un nombre reordenado puntúa cerca de 1,0 en
coincidencia de tokens y por debajo de 0,8 en similitud de caracteres, y el promedio hundiría una
coincidencia genuina por debajo del umbral. `CapitalAdequacy` implementa Basilea III donde el
colchón de conservación **no es un piso**: una institución por debajo de él enfrenta restricciones
de distribución, no está en incumplimiento, ya que el colchón existe para consumirse en una
recesión. `ExpectedCreditLoss` compone la probabilidad de incumplimiento a lo largo de la vida del
crédito en vez de multiplicarla: 2% anual durante 20 años es 33,2%, no 40%, porque una cuenta solo
puede incumplir una vez.

| Responsabilidad | Clase | Notas |
|---|---|---|
| Coincidencia de nombres | `NameMatcher` | Jaro-Winkler + tokens + distancia de edición, combinados por el máximo |
| Cribado | `SanctionsScreening`, `SanctionedParty`, `ScreeningHit` | Umbral deliberadamente bajo: una coincidencia perdida es un delito |
| Monitoreo | `monitoring/Structuring`, `monitoring/Velocity` | Structuring sobre una ventana móvil; velocity contra el propio historial de la cuenta |
| Capital | `CapitalAdequacy`, `RiskWeight`, `RiskWeightedExposure` | Colchón de conservación de Basilea III como restricción de distribución, no como mínimo |
| Riesgo de crédito | `ExpectedCreditLoss` | La PD vitalicia de IFRS 9 se compone, no se multiplica |
| Liquidez | `LiquidityCoverage`, `StableFunding`, `HqlaLevel`, `OutflowCategory` | Topes de activo/entrada del LCR; NSFR con penalización por gravamen |
| Riesgo operacional | `OperationalRisk`, `MarketRisk` | Cálculo de capital por tramo marginal |

---

### ⚙️ services-ts — la capa de servicios

TypeScript en Node ≥ 22.6, ejecutado con el `--test` y el type stripping nativos de Node: sin paso
de build, sin Jest. `packages/kernel/src/money.ts` reimplementa el dinero como unidades menores
`bigint` (el entero seguro de JavaScript termina alrededor de 9,007e15, aproximadamente 90 billones
de centavos, incómodo para un total de liquidación diario) y prohíbe que los montos crucen la
frontera como números JSON. `services/webhooks` firma el timestamp *dentro* del payload HMAC y
compara en tiempo constante; `services/cnab/src/banks/` modela cinco bancos como cinco algoritmos
de dígito de control distintos porque se contradicen entre sí (el de Itaú depende de la cuenta, el
de Bradesco puede ser legítimamente la letra `P`, el de Banco do Brasil no existe para convenios
largos).

| Paquete / Servicio | Archivo | Notas |
|---|---|---|
| Kernel | `packages/kernel/src/money.ts`, `currency.ts` | Unidades menores `bigint`, formato de cable en cadena en la frontera |
| HTTP | `packages/http/src/router.ts` | Los segmentos literales vencen a los parámetros; los parámetros de ruta no pueden atravesar |
| BFF | `services/bff/src/api.ts` | Verificación de propiedad de cuenta por solicitud |
| Webhooks | `services/webhooks/src/signature.ts`, `delivery.ts` | HMAC con timestamp dentro del payload, rotación multi-clave, reintento con jitter |
| Open Finance | `services/openfinance/src/consent.ts`, `resources.ts`, `fapi.ts` | Ciclo de vida del consentimiento, APIs paginadas, registro dinámico de cliente FAPI |
| CNAB | `services/cnab/src/record.ts`, `remittance.ts`, `occurrence.ts`, `banks/*.ts` | Cinco dialectos de banco: `itau.ts`, `bradesco.ts`, `bancodobrasil.ts`, `caixa.ts`, `santander.ts` |
| Extractos | `services/statements/src/ofx.ts`, `csv.ts` | OFX como SGML (no XML); CSV con protección contra inyección de fórmulas |
| Notificaciones | `services/notifications/src/notify.ts` | Plantillas que no pueden llevar una credencial |

---

### 🌐 web-js — banca por internet sin framework

Módulos ES puros cargados directamente por `index.html` (banca por internet) y `admin.html` (una
consola de operaciones con aprobación maker-checker), sin bundler y sin framework. `money-input.js`
renderiza un entero de centavos como un campo de moneda enmascarado: escribir `1`, `2`, `3` produce
`R$ 0,01`, `R$ 0,12`, `R$ 1,23`, lo que elimina el cursor saltarín y la coma decimal borrable
comunes en campos de moneda ingenuos. `statement.js` calcula su saldo corriente **hacia atrás** a
partir de la cifra final ya en pantalla, y escapa descripciones de texto libre porque un pagador
Pix controla lo que dice la línea de remesa.

| Archivo | Responsabilidad | Notas |
|---|---|---|
| `src/money-input.js` | Campo de moneda | Máscara de entero en centavos, probado en `tests/money-input.test.js` |
| `src/pix-key.js` | Campo de clave Pix | Manejo de entrada para los cinco tipos de clave |
| `src/statement.js` | Renderización del extracto | Saldo corriente regresivo desde la cifra final; escapa texto controlado por el pagador |
| `src/approval.js` | Maker-checker | Flujo de aprobación usado por `admin.html` |
| `index.html` | Página de banca por internet | Sin paso de build, `<script type="module">` |
| `admin.html` | Consola de operaciones | Superficie de aprobación maker-checker |

---

</details>

## 💼 Reglas de Negocio

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Libro mayor y cuentas

| # | Regla | Aplicación |
|---|------|-------------|
| RN-01 | Un asiento debe balancear dentro de cada moneda de forma independiente | `JournalEntry.validated()` lanza `UnbalancedEntryException` nombrando la moneda y la diferencia exacta |
| RN-02 | Los asientos nunca se editan ni se borran, solo se revierten | `JournalEntry.reversal()` crea un nuevo asiento con cada posting invertido |
| RN-03 | Una reversión deriva una referencia nueva en vez de reutilizar la original | Evita que la verificación de duplicados rechace la corrección, y mantiene la reentrega idempotente |
| RN-04 | El saldo disponible es el saldo menos la suma de los bloqueos activos, no una cifra mantenida por separado | `BankAccount` lo calcula desde el estado de `Hold` |
| RN-05 | Los bloqueos de autorización de tarjeta expiran a los 7 días; los bloqueos judiciales nunca expiran ni pueden recibir plazo | `Hold`, `HoldReason` |
| RN-06 | Los bloqueos se liberan íntegramente, nunca parcialmente | Una liberación parcial dejaría un residuo que nada limpia jamás |
| RN-07 | El bloqueo es asimétrico: una cuenta congelada deja de pagar pero sigue recibiendo | `AccountStatus` |
| RN-08 | Una cuenta de pago no puede tener sobregiro; su saldo debe estar segregado, no prestado | `AccountKind`, `BankAccount` |

### Pix

| # | Regla | Aplicación |
|---|------|-------------|
| RN-09 | Todo motivo de rechazo declara si el dinero del pagador debe devolverse | `RejectionReason.requiresReturn()`: verdadero solo cuando la etapa de fallo es `AFTER_SETTLEMENT` |
| RN-10 | Un código de rechazo no reconocido se trata como incierto, no como "no se movió dinero" | `RejectionReason.stageOf()` asume `Stage.UNCERTAIN` para códigos desconocidos |
| RN-11 | Los identificadores de extremo a extremo deben ser únicos bajo alta concurrencia | Probado generando 50.000 en un minuto, todos distintos |
| RN-12 | El CRC del BR Code cubre su propia etiqueta y longitud | `Crc16`, verificado contra el valor de control publicado `0x29B1` |

### Boleto y tarjetas

| # | Regla | Aplicación |
|---|------|-------------|
| RN-13 | El factor de vencimiento vuelca de 9999 a 1000, nunca a 0 (0 significa "sin fecha de vencimiento") | Constantes de ciclo de `DueDateFactor` y `of(LocalDate)` |
| RN-14 | El código de barras y la línea digitable usan esquemas de dígito de control diferentes e independientes | `Barcode` (mod-11) vs. `LinhaDigitavel`/`CheckDigits` (mod-10 × 3) |
| RN-15 | Los rangos de Elo se verifican antes que los de Visa | `CardScheme`: los rangos de Elo son un subconjunto estricto de los de Visa |
| RN-16 | Los campos privados de Mastercard y Visa se modelan como dos tipos separados | `MastercardPds` (TLV) y `VisaPrivateFields` (posicional): ningún parser compartido puede expresar ambos |

### Crédito, cambio y mensajería

| # | Regla | Aplicación |
|---|------|-------------|
| RN-17 | La última cuota absorbe el redondeo para que el cronograma cierre en exactamente cero | `AmortizationSchedule` |
| RN-18 | El CET es una tasa interna de retorno, nunca comisiones sumadas a la tasa nominal | `TotalCost`, resuelto por bisección |
| RN-19 | El componente diario del IOF tiene tope de 365 días | `Iof` |
| RN-20 | Un extracto MT940 o camt.053 debe cuadrar en el parseo: final = inicial + todas las líneas | `Mt940`, `Camt053` |
| RN-21 | La traducción MT⇄ISO 20022 reporta lo que descarta en vez de truncar silenciosamente | `MtTranslator` |

---

</details>

## ✅ Requisitos Funcionales

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| ID | Requisito | Prioridad | Estado |
|----|-------------|----------|--------|
| RF-01 | Construir asientos de partida doble balanceados en múltiples monedas | 🔴 Alta | ✅ Implementado |
| RF-02 | Revertir un asiento sin editarlo ni borrarlo | 🔴 Alta | ✅ Implementado |
| RF-03 | Calcular un balance de comprobación y extracto por cuenta a partir de los asientos | 🔴 Alta | ✅ Implementado |
| RF-04 | Gestionar bloqueos de cuenta con comportamiento de expiración distinto por motivo | 🔴 Alta | ✅ Implementado |
| RF-05 | Calcular el saldo disponible y autorizar o rechazar un débito | 🔴 Alta | ✅ Implementado |
| RF-06 | Normalizar y validar los cinco tipos de clave Pix | 🔴 Alta | ✅ Implementado |
| RF-07 | Construir e interpretar el BR Code con CRC-16 verificado | 🔴 Alta | ✅ Implementado |
| RF-08 | Clasificar motivos de rechazo Pix por etapa de liquidación y obligación de devolución | 🔴 Alta | ✅ Implementado |
| RF-09 | Resolver reclamos de propiedad y portabilidad de clave en el DICT | 🟡 Media | ✅ Implementado |
| RF-10 | Calcular multa e intereses diarios de la Cobrança Pix | 🟡 Media | ✅ Implementado |
| RF-11 | Programar pagos Pix Automático y Pix Agendado | 🟡 Media | ✅ Implementado |
| RF-12 | Calcular los dígitos de control del código de barras y la línea digitable del boleto | 🔴 Alta | ✅ Implementado |
| RF-13 | Resolver el factor de vencimiento a través de su vuelco de 2025 | 🔴 Alta | ✅ Implementado |
| RF-14 | Generar y verificar archivos de remesa CNAB 240 contra sus propios trailers | 🔴 Alta | ✅ Implementado |
| RF-15 | Validar un PAN vía Luhn y detectar su marca | 🔴 Alta | ✅ Implementado |
| RF-16 | Empaquetar y desempaquetar mensajes ISO 8583 con bitmaps primario y secundario | 🔴 Alta | ✅ Implementado |
| RF-17 | Interpretar campos privados de red de Mastercard y Visa | 🟡 Media | ✅ Implementado |
| RF-18 | Gestionar el ciclo de disputa de tarjeta y la transferencia de responsabilidad 3-D Secure | 🟡 Media | ✅ Implementado |
| RF-19 | Calcular cronogramas de amortización Price y SAC | 🔴 Alta | ✅ Implementado |
| RF-20 | Calcular el CET por bisección y el IOF con su tope de 365 días | 🔴 Alta | ✅ Implementado |
| RF-21 | Cotizar y convertir divisas con spreads a dos lados y tasas cruzadas | 🟡 Media | ✅ Implementado |
| RF-22 | Construir, interpretar y traducir mensajes SWIFT MT e ISO 20022 | 🟡 Media | ✅ Implementado |
| RF-23 | Cribar contrapartes contra listas de sanciones con umbral ajustable | 🔴 Alta | ✅ Implementado |
| RF-24 | Calcular índices de capital de Basilea III y pérdida crediticia esperada IFRS 9 | 🟡 Media | ✅ Implementado |
| RF-25 | Renderizar un campo de moneda enmascarado y un campo de clave Pix en el navegador | 🟡 Media | ✅ Implementado |
| RF-26 | Firmar y verificar entregas de webhook con rotación de claves | 🟡 Media | ✅ Implementado |

---

</details>

## ⚡ Requisitos No Funcionales

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| ID | Categoría | Requisito | Objetivo |
|----|----------|-------------|--------|
| RNF-01 | ⚡ Rendimiento | La aritmética de dinero no debe asignar más allá de un `long`/`bigint` por operación | Ningún `BigDecimal`/`double` en la ruta caliente |
| RNF-02 | 🎯 Corrección | La asignación de dinero no debe perder una unidad menor en ninguna división | Verificado sobre 20.000 montos y pesos aleatorios |
| RNF-03 | 🎯 Corrección | El balance de comprobación debe totalizar exactamente cero en cada moneda | Verificado sobre 2.000 asientos y reversiones aleatorios |
| RNF-04 | 🎯 Corrección | Los cronogramas de amortización deben cerrar en exactamente cero | Verificado sobre 3.000 préstamos aleatorios |
| RNF-05 | 🎯 Corrección | Los viajes de ida y vuelta de FX no deben crear ni destruir valor | Verificado sobre 5.000 idas y vueltas por ambos lados de una cotización |
| RNF-06 | 🔐 Seguridad | Las firmas de webhook deben compararse en tiempo constante | `services/webhooks/src/signature.ts` |
| RNF-07 | 🔐 Seguridad | El parseo de XML debe rechazar entidades externas | `xml/XmlParser` (ISO 20022) |
| RNF-08 | 🔐 Seguridad | La exportación CSV debe protegerse contra inyección de fórmulas | `services/statements/src/csv.ts` |
| RNF-09 | 🔐 Seguridad | El PAN y el bloque PIN deben enmascararse en cualquier salida de log | Registro de mensajes ISO 8583 |
| RNF-10 | 🧩 Portabilidad | Ninguna dependencia compilada más allá del JDK y JUnit para el núcleo Java | `pom.xml`: una única dependencia de prueba `junit-jupiter` |
| RNF-11 | 🧩 Portabilidad | La capa de navegador debe ejecutarse sin paso de build | `index.html`/`admin.html` cargan módulos ES directamente |
| RNF-12 | 📏 Determinismo | Entradas idénticas deben siempre codificar a dígitos de control y mensajes idénticos | Las pruebas de propiedad lo afirman en todos los esquemas de dígito de control |
| RNF-13 | 🧪 Verificabilidad | Todo algoritmo se verifica contra una fuente de verdad externa a la implementación | Vectores de prueba publicados, valores de registro ISO, identidades aritméticas |
| RNF-14 | 📚 Mantenibilidad | Cada módulo Java tiene una responsabilidad única y declarada, y depende solo de `numeraire-common` y, cuando hace falta, de `numeraire-ledger`/`numeraire-accounts` | Lista de módulos de `pom.xml` y estructura de paquetes |
| RNF-15 | ⏱️ Concurrencia | La generación de identificadores de extremo a extremo debe estar libre de colisiones bajo carga en ráfaga | 50.000 generados en un minuto, todos distintos |
| RNF-16 | 🌍 Internacionalización | El manejo de moneda debe ser correcto para monedas de cero, dos, tres y cuatro decimales simultáneamente | Tabla `Currencies` (JPY, la mayoría de monedas ISO, KWD, CLF) |

---

</details>

## 🗄️ Modelo de Datos

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

No hay base de datos en este repositorio; el modelo de persistencia del libro mayor son **objetos
en memoria con una API de solo inserción**. El diagrama entidad-relación de abajo modela la forma
de dominio que `Ledger`, `JournalEntry`, `Posting` y `BankAccount` expresan en código: la forma que
tomaría un esquema si este proyecto añadiera un almacén, lo que `ROADMAP.md` declara llanamente que
no hace, deliberadamente.

### Diagrama Entidad-Relación

```mermaid
erDiagram
    LEDGER_ACCOUNT ||--o{ POSTING : "recibe"
    JOURNAL_ENTRY ||--|{ POSTING : "contiene"
    JOURNAL_ENTRY ||--o| JOURNAL_ENTRY : "revierte"
    BANK_ACCOUNT ||--|| LEDGER_ACCOUNT : "mapea a"
    BANK_ACCOUNT ||--o{ HOLD : "lleva"
    BANK_ACCOUNT ||--o{ CARD_TRANSACTION : "autoriza"
    CARD_TRANSACTION ||--o| DISPUTE : "puede generar"

    LEDGER_ACCOUNT {
        string accountCode PK "consolidación por prefijo"
        string accountType "activo/pasivo/patrimonio/ingreso/gasto"
    }
    JOURNAL_ENTRY {
        string entryId PK "EntryId, basado en ULID"
        date valueDate "cuenta para intereses y período"
        datetime recordedAt "cuándo lo supo el sistema"
        string reference "id externo: id extremo a extremo Pix, trace de tarjeta"
        string reverses FK "EntryId del original, si es una reversión"
    }
    POSTING {
        string entryId FK
        string accountCode FK
        string side "DEBIT o CREDIT"
        long minorUnits "monto con signo, entero"
        string currency "código ISO 4217"
        string narrative "descripción de línea opcional"
    }
    BANK_ACCOUNT {
        string accountNumber PK "sucursal + cuenta + dígito de control"
        string kind "cuenta corriente / cuenta de pago"
        string status "estado de bloqueo asimétrico"
    }
    HOLD {
        string holdId PK
        string reason "CARD_AUTHORISATION / JUDICIAL"
        long minorUnits "monto bloqueado"
        date expiresAt "nulo para bloqueos judiciales"
    }
    CARD_TRANSACTION {
        string traceNumber PK
        string pan "enmascarado en cualquier log"
        string processingCode
        string responseCode
    }
    DISPUTE {
        string disputeId PK
        string chargebackReason FK
        date deadline "ventana del ciclo de disputa"
    }
```

### Estructuras en memoria y formatos de cable

| Estructura / Formato | Mantenido o producido por | Notas |
|-----------|---------|-------|
| Lista de asientos de solo inserción | `Ledger` | Ninguna operación de actualización o eliminación existe en el tipo |
| Mapa de saldo por moneda | `JournalEntry.validated()` | Descartado tras la verificación de balance |
| Lista de bloqueos activos | `BankAccount` | Recorrida para calcular el saldo disponible en cada consulta |
| BR Code | `numeraire-pix` | Cadena TLV EMV, plantilla `br.gov.bcb.pix`, trailer CRC-16 |
| CNAB 240 | `numeraire-boleto`, `services/cnab` | Registros de ancho fijo, conteos y totales autoverificados |
| ISO 8583 | `numeraire-cards` | Mensaje con prefijo de bitmap, campos LLVAR/LLLVAR |
| SWIFT MT | `numeraire-swift` | Estructura de texto en cinco bloques, montos en coma decimal |
| ISO 20022 | `numeraire-iso20022` | XML, sumas de control calculadas desde el contenido, no aceptadas tal cual |

---

</details>

## 🔄 Flujos del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Secuencia de Pago Pix

```mermaid
sequenceDiagram
    autonumber
    participant Payer as 🙍 Pagador
    participant PSP1 as 🏦 PSP del Pagador
    participant SPI as 🏛️ SPI (Banco Central)
    participant PSP2 as 🏦 PSP del Beneficiario
    participant Payee as 🙎 Beneficiario

    Payer->>PSP1: Escanea el BR Code (BrCode.parse)
    PSP1->>PSP1: Valida el CRC-16 (Crc16)
    PSP1->>PSP1: Verifica el saldo disponible (BankAccount)
    alt Fondos insuficientes o bloqueados
        PSP1-->>Payer: RejectionReason (AM04 / SL02), BEFORE_SETTLEMENT
    else Fondos disponibles
        PSP1->>SPI: Envía con EndToEndId
        SPI->>PSP2: Enruta a la institución del beneficiario
        alt Cuenta del beneficiario bloqueada/cerrada
            PSP2-->>SPI: AC06 / AC07, AFTER_SETTLEMENT
            SPI-->>PSP1: Devolución debida (requiresReturn=true)
            PSP1-->>Payer: "Debitado, será reembolsado"
        else Liquida
            PSP2->>Payee: Acredita la cuenta (JournalEntry)
            PSP2-->>SPI: Confirmación
            SPI-->>PSP1: Confirmación
            PSP1-->>Payer: Comprobante de "Pagado"
        end
    end
```

### Ciclo de Vida del Boleto

```mermaid
stateDiagram-v2
    [*] --> Registered: Registro creado
    Registered --> AwaitingPayment: Código de barras + línea digitable emitidos
    AwaitingPayment --> Paid: El pago coincide con el ciclo de DueDateFactor
    AwaitingPayment --> Overdue: la fecha valor pasa el vencimiento
    Overdue --> Paid: Pago tardío aceptado
    Overdue --> Cancelled: Cancelación instruida
    AwaitingPayment --> Cancelled: Cancelación instruida
    Paid --> [*]
    Cancelled --> [*]

    note right of AwaitingPayment
        DueDateFactor resuelto al
        ciclo más cercano a la fecha de lectura,
        porque 1000 significa tanto
        3 jul 2000 como 22 feb 2025
    end note
```

### Flujo de Asiento en Partida Doble

```mermaid
flowchart TD
    START(["El llamador arma JournalEntry.Builder"]) --> POST["debit() / credit() por cuenta"]
    POST --> BUILD["se invoca build()"]
    BUILD --> GROUP["validated(): suma minorUnits con signo por CurrencyUnit"]
    GROUP --> CHECK{"¿toda moneda con neto == 0?"}
    CHECK -->|No| THROW["lanza UnbalancedEntryException\nnombra moneda + diferencia exacta"]
    CHECK -->|Sí| ENTRY["JournalEntry construido, inmutable"]
    ENTRY --> LEDGER["Ledger.record(entry)"]
    LEDGER --> TB["TrialBalance recalculado desde todos los asientos"]
    TB --> STMT["StatementLine renderizado por cuenta"]
    THROW --> REJECT(["El llamador debe corregir los postings y reintentar"])

    style START fill:#1565C0,color:#fff
    style THROW fill:#BF360C,color:#fff
    style ENTRY fill:#2E7D32,color:#fff
```

### Autorización a Liquidación de Tarjeta

```mermaid
sequenceDiagram
    autonumber
    participant Card as 💳 Titular de la tarjeta
    participant Merch as 🏪 Comercio
    participant Iss as 🏦 Emisor (numeraire-cards)
    participant Ledger as 📒 numeraire-ledger

    Card->>Merch: Presenta el PAN
    Merch->>Iss: ISO 8583 0100 (Solicitud de Autorización)
    Iss->>Iss: Pan.isValid() — verificación Luhn
    Iss->>Iss: CardScheme.detect() — Elo antes que Visa
    Iss->>Iss: Verificación de saldo disponible (BankAccount)
    alt Rechazado
        Iss-->>Merch: 0110 con ResponseCode (rechazo)
    else Aprobado
        Iss->>Ledger: Bloqueo creado (CARD_AUTHORISATION, expira en 7 días)
        Iss-->>Merch: 0110 Aprobado
        Note over Iss,Ledger: CardTransaction: evento de autorización
        Merch->>Iss: Archivo de compensación (lote)
        Iss->>Ledger: Bloqueo liberado, JournalEntry asentado
        Note over Iss,Ledger: CardTransaction: evento de compensación
        Iss->>Ledger: JournalEntry de liquidación (emisor <-> marca)
        Note over Iss,Ledger: CardTransaction: evento de liquidación
    end
```

### Cálculo de CET / Amortización

```mermaid
flowchart TD
    START(["Principal, tasa, plazo, comisiones del préstamo"]) --> SCHED{"¿Price o SAC?"}
    SCHED -->|Price| PRICE["Cuota constante"]
    SCHED -->|SAC| SAC["Amortización constante"]
    PRICE --> LAST["La última cuota absorbe\nel redondeo acumulado"]
    SAC --> LAST
    LAST --> ZERO{"¿Saldo == 0 exactamente?"}
    ZERO -->|No| BUG["Falla de prueba: es un defecto,\nno un residuo de redondeo"]
    ZERO -->|Sí| BISECT["TotalCost: resuelve TIR por bisección\nsobre el flujo de caja real"]
    BISECT --> CET["CET"]

    style START fill:#1565C0,color:#fff
    style BUG fill:#BF360C,color:#fff
    style CET fill:#2E7D32,color:#fff
```

---

</details>

## 🔐 Seguridad

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Controles Implementados

| Control | Implementación | Efecto |
|---------|-----------------|--------|
| Comparación de firma en tiempo constante | `services/webhooks/src/signature.ts` | Previene ataques de temporización contra la verificación HMAC |
| Timestamp firmado dentro del payload | `services/webhooks/src/signature.ts` | Una firma capturada no puede reproducirse contra otro timestamp |
| Verificación multi-clave | `services/webhooks/src/signature.ts` | La rotación de claves tiene una ventana de solapamiento segura |
| Rechazo de entidad externa en XML | `numeraire-iso20022/xml/XmlParser` | Rechaza resolver entidades externas al interpretar mensajes pacs/camt/pain |
| Enmascaramiento de PAN y bloque PIN | Registro ISO 8583 de `numeraire-cards` | Los datos sensibles de tarjeta nunca aparecen completos en una línea de log |
| Protección contra inyección de fórmulas en CSV | `services/statements/src/csv.ts` | Neutraliza `=`, `+`, `-`, `@` al inicio sin romper montos negativos legítimos |
| Notificaciones sin credenciales | `services/notifications/src/notify.ts` | Las plantillas son estructuralmente incapaces de incrustar una contraseña o token |
| Escape de descripción en extractos | `web-js/src/statement.js` | Un pagador Pix controla la línea de remesa; se escapa antes de renderizar |
| Verificación de propiedad por solicitud | `services/bff/src/api.ts` | Toda solicitud se verifica contra la cuenta dueña del recurso, no solo se autentica |
| Flujo Open Finance alineado con FAPI | `services/openfinance/src/fapi.ts` | El algoritmo se toma del registro (no del token), se verifican audiencia y ventana de vigencia, PKCE es obligatorio |

### Limitaciones de Seguridad Conocidas

> [!WARNING]
> Este proyecto no tiene material criptográfico real, integración con HSM, ni terminación mTLS.
> Verifica las *reglas* que un sistema seguro debe satisfacer; no implementa la infraestructura de
> transporte o custodia de claves que haría esas reglas exigibles en producción.

| Limitación | Riesgo | Camino de mitigación |
|------------|------|------------------|
| Sin verificación de firma JWS contra claves reales | Un token falsificado pasaría las verificaciones estructurales en `fapi.ts` | Integrar un HSM o un servicio gestionado de gestión de claves antes de cualquier despliegue real |
| Sin mTLS | Nada aquí termina ni verifica un certificado de cliente | Terminar mTLS en un gateway real frente a la capa de servicios |
| Sin registro de auditoría persistente | Un libro mayor en memoria no puede reproducirse forense mente tras reiniciar el proceso | Añadir un almacén de solo inserción a prueba de manipulación como primera pieza de infraestructura real |
| Sin límite de tasa en el enrutador BFF | `packages/http/src/router.ts` ordena rutas pero no las limita | Añadir una capa de token-bucket en el gateway |
| El umbral de cribado de sanciones es ilustrativo | Un despliegue en producción debe ajustarlo contra una watchlist real y un presupuesto de falsos positivos | Calibrar el umbral de `SanctionsScreening` con aprobación de cumplimiento antes de usar |
| Sin gestión de secretos | Cualquier material de clave usado en las pruebas es en línea y no es de producción | Externalizar a una bóveda antes de conectar a un riel real |
| El PAN de tarjeta es una `String` de Java en memoria | No se mantiene en un búfer mutable y borrable | Mover a un arreglo de bytes borrable si esto se convierte en un emisor real |

---

</details>

## 🚀 Instalación & Ejecución

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Prerrequisitos

```bash
# Java 21 o posterior
java -version

# Node 22.6 o posterior (para services-ts y web-js)
node --version

# No es necesario tener Maven preinstalado si se usa el wrapper;
# un Maven de sistema funciona igual de bien
mvn -version
```

### Build

```bash
# Desde la raíz del repositorio -- construye los 17 módulos Java
mvn -o test

# Empaqueta la aplicación de demostración en un jar ejecutable
mvn -o package -DskipTests
```

### Ejecución

```bash
# Ejecuta la demostración narrada en línea de comandos (Pix, libro mayor, rechazos)
java -jar core-java/numeraire-app/target/numeraire.jar demo

# Servicios TypeScript -- sin paso de build, ejecuta .ts directamente
cd services-ts
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# Verificación de tipos sin emitir
npm run typecheck

# Capa de navegador -- sin bundler
cd ../web-js
node --test "tests/*.test.js"
# luego abra index.html (banca por internet) o admin.html (consola de operaciones)
# directamente en un navegador -- ambos cargan módulos ES sin necesitar servidor
```

### Objetivos & Scripts

| Comando | Ubicación | Efecto |
|---------|----------|--------|
| `mvn -o test` | raíz del repo | Ejecuta las 843 pruebas JUnit en los 17 módulos |
| `mvn -o package -DskipTests` | raíz del repo | Construye `numeraire-app/target/numeraire.jar` |
| `npm test` | `services-ts/` | `node --test` sobre `packages/*/tests` y `services/*/tests` |
| `npm run typecheck` | `services-ts/` | `tsc --noEmit` |
| `npm test` | `web-js/` | `node --test tests/*.test.js` |

### Configuración de Build

| Parámetro | Valor | Fuente |
|---------|-------|--------|
| Release de Java | 21 | `pom.xml` → `maven.compiler.release` |
| Versión de JUnit | 5.12.2 | `pom.xml` → propiedad `junit.version` |
| Plugin Surefire | 3.5.3 | `pom.xml` `pluginManagement` |
| Plugin Jar | 3.4.1 | `pom.xml` `pluginManagement` |
| Piso del motor Node | ≥ 22.6 | `services-ts/package.json` → `engines.node` |
| Tipo de módulo | ESM (`"type": "module"`) | tanto `services-ts/package.json` como `web-js/package.json` |

---

</details>

## 🧪 Pruebas Automatizadas

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Arquitectura de Pruebas

```mermaid
flowchart LR
    subgraph JAVA["☕ Java — JUnit 5, 843 pruebas"]
        J1["Pruebas unitarias\npor clase"]
        J2["Pruebas de propiedad\ninvariantes con entrada aleatoria"]
        J3["Pruebas de vector\nvalores de control publicados"]
    end
    subgraph TS["🟦 TypeScript — node --test, 235 pruebas"]
        T1["Pruebas unitarias\npor servicio"]
        T2["Pruebas de formato de cable\nmoney/currency del kernel"]
    end
    subgraph JS["🟨 JavaScript — node --test, 48 pruebas"]
        S1["Pruebas unitarias adyacentes al DOM\nenmascaramiento, escape"]
    end

    J1 & J2 & J3 --> RESULT["código de salida de mvn -o test"]
    T1 & T2 --> RESULT2["código de salida de npm test"]
    S1 --> RESULT3["código de salida de npm test"]

    style JAVA fill:#1565C0,color:#fff
    style TS fill:#2E7D32,color:#fff
    style JS fill:#6A1B9A,color:#fff
```

### Suites de Prueba por Módulo (Java, 843 pruebas en total)

| Módulo | Pruebas | Enfoque |
|--------|-------|-------|
| `numeraire-common` | 53 | Money, 34 monedas, CPF/CNPJ/IBAN/BIC/ABA, ULID, calendarios, conteo de días |
| `numeraire-ledger` | 27 | Asientos balanceados, libro de solo inserción, reversiones, balance de comprobación |
| `numeraire-accounts` | 23 | Bloqueos, bloqueo asimétrico, esquemas de dígito de control |
| `numeraire-pix` | 82 | Motivos de rechazo, normalización de clave, BR Code, DICT, Cobrança, Saque/Troco |
| `numeraire-boleto` | 36 | Código de barras, línea digitable, vuelco del factor de vencimiento, pagabilidad |
| `numeraire-cards` | 137 | Luhn, detección de marca, ISO 8583, campos privados, disputas, ciclo de vida |
| `numeraire-lending` | 56 | Price/SAC, CET, IOF, morosidad, provisionamiento |
| `numeraire-fx` | 35 | Cotizaciones, spreads, cruzadas, forwards, riesgo de Herstatt |
| `numeraire-swift` | 47 | Estructura de bloques MT, MT103/MT202/MT940 |
| `numeraire-iso20022` | 119 | pacs/camt/pain, traducción MT, verificador de esquema |
| `numeraire-spb` | 29 | Ventana de liquidación STR, devolución especial de Pix |
| `numeraire-sepa` | 33 | Latencia de mandato, tipos de secuencia, R-transactions |
| `numeraire-ach` | 46 | Bloqueo NACHA, totales de hash, códigos SEC, Fedwire |
| `numeraire-treasury` | 20 | Escalera de liquidez, requisito de reservas, nostro |
| `numeraire-compliance` | 35 | Coincidencia de nombres, cribado, structuring, velocity |
| `numeraire-regulatory` | 65 | Basilea III, IFRS 9, LCR, NSFR, riesgo operacional |
| `numeraire-app` | — | Solo demostración, sin clase de prueba dedicada |

### Suites TypeScript y JavaScript

| Suite | Pruebas | Enfoque |
|-------|-------|-------|
| `services/cnab` | 93 | Cinco dialectos de banco, archivo de remesa, códigos de ocurrencia/devolución |
| `services/openfinance` | 56 | Ciclo de vida del consentimiento, recursos, FAPI |
| `packages/http` + `services/bff` | 19 | Especificidad del enrutador, verificación de propiedad |
| `services/webhooks` | 17 | HMAC, política de reintentos |
| `services/statements` | 17 | OFX SGML, protección CSV |
| `services/notifications` | 19 | Plantillas sin credenciales |
| `packages/kernel` | 14 | Dinero `bigint`, tabla de monedas |
| `web-js` | 48 | Campo de moneda, campo de clave Pix, extracto, maker-checker |

### Ejecutando las Pruebas

```bash
# Todas las pruebas Java, los 17 módulos
mvn -o test

# Un solo módulo
mvn -o test -pl core-java/numeraire-pix

# Todas las pruebas TypeScript
cd services-ts && node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# Todas las pruebas JavaScript
cd web-js && node --test "tests/*.test.js"
```

### Lista de Verificación de Aceptación Manual

| # | Verificación | Resultado Esperado |
|---|-------|------------------|
| 1 | Ejecutar `mvn -o test` desde la raíz del repo | Las 843 pruebas pasan, el build tiene éxito |
| 2 | Ejecutar el jar de demostración | El recorrido narrado termina con un balance de comprobación en cero |
| 3 | Alimentar el validador de IBAN con los propios ejemplos del registro ISO 13616 | Cada uno valida y sus dígitos de control se recalculan de forma idéntica |
| 4 | Codificar un boleto que vence el 22 feb 2025 y otro el 3 jul 2000 | Ambos producen el factor `1000`; solo el contexto de la fecha de lectura los desambigua |
| 5 | Abrir `index.html` en un navegador sin servidor en ejecución | La página carga y el campo de moneda enmascara la entrada correctamente |
| 6 | Abrir `admin.html` y enviar una aprobación | El flujo maker-checker exige un segundo aprobador antes de completarse |
| 7 | Ejecutar `npm test` en `services-ts` | Las 235 pruebas pasan |
| 8 | Ejecutar `npm test` en `web-js` | Las 48 pruebas pasan |

---

</details>

## 📊 Métricas & Monitorización

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Métricas del Código

| Métrica | Valor | Fuente |
|--------|-------|--------|
| Total de archivos (Java + TS + JS + config + docs) | 286 | Escaneo del repositorio |
| Total de pruebas automatizadas | 1.126 | `843` Java + `235` TypeScript + `48` JavaScript |
| Módulos Maven Java | 17 (18 contando `numeraire-app` como entregable distinto) | `pom.xml` `<modules>` |
| Archivos fuente Java (excluyendo pruebas) | ~140 | `core-java/*/src/main/java` |
| Archivos fuente TypeScript | ~24 | `services-ts/**/*.ts` (excluyendo pruebas) |
| Archivos fuente JavaScript | 4 | `web-js/src/*.js` |
| Monedas modeladas | 34 | `Currencies` |
| Códigos de rechazo Pix modelados | 29 | `RejectionReason` |
| Convenciones de conteo de días | 6 | `numeraire-common/time` |
| Clases de mensaje ISO 20022 | 10 | `numeraire-iso20022` |
| Dialectos de banco CNAB | 5 | `services-ts/services/cnab/src/banks` |

### Señales de Runtime (lo que un despliegue real necesitaría vigilar)

| Señal | De dónde vendría | Por qué importa |
|--------|---------------------------|-----------------|
| Balance de comprobación por moneda | `TrialBalance` | Debe ser exactamente cero; cualquier desviación indica un defecto, no ruido a suavizar |
| Tasa de rechazo Pix por `Stage` | Clasificación de `RejectionReason` | Una tasa `AFTER_SETTLEMENT` creciente significa volumen de devolución creciente, no solo fallos |
| Distribución del CET entre préstamos emitidos | `TotalCost` | Señal de divulgación regulatoria y de riesgo de portafolio |
| Latencia entre bloqueo y liberación | `Hold` / `AccountStatus` | Los bloqueos de tarjeta deben liberarse en o antes de su plazo de 7 días |
| Eventos de pérdida en la traducción MT/ISO 20022 | `MtTranslator` | Cada pérdida reportada es una señal de calidad de datos para el sistema emisor |
| Tasa de reintento de entrega de webhook | `services/webhooks/delivery.ts` | Una tasa de reintento creciente señala un receptor fallando antes de que se reporte |

### Comandos de Diagnóstico

```bash
# Contar anotaciones @Test (una aproximación del número de pruebas)
grep -rho "@Test" core-java | wc -l

# Ejecutar las pruebas de un módulo con salida detallada
mvn -o test -pl core-java/numeraire-ledger -Dsurefire.printSummary=true

# Listar los módulos Maven declarados
grep '<module>' pom.xml
```

### Códigos de Resultado Estandarizados

| Familia de código | Significado | Ejemplo |
|-------------|---------|---------|
| Códigos de motivo externos ISO 20022 | Por qué se rechazó o devolvió un mensaje | `ReasonCode` (`numeraire-iso20022`) |
| Motivos de rechazo Pix | Códigos de cuatro caracteres derivados de ISO 20022 | `RejectionReason` (`numeraire-pix`) |
| Códigos de respuesta ISO 8583 | Disposición de autorización de tarjeta | `ResponseCode` (`numeraire-cards`) |
| Códigos de devolución NACHA | Por qué se devolvió un asiento ACH | `ReturnCode` (`numeraire-ach`) |
| R-transactions SEPA | Reject / Return / Refund / Reversal / Refusal | `RTransaction` (`numeraire-sepa`) |
| Códigos de ocurrencia CNAB | Por qué se rechazó un registro o pago de boleto | `services/cnab/src/occurrence.ts` |

---

</details>

## ⚠️ Limitaciones Conocidas

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

> [!IMPORTANT]
> `ROADMAP.md` es la fuente autorizada para esta sección. Toda limitación listada ahí está
> **ausente por diseño**, no por omisión: el propósito declarado del proyecto es la aritmética de
> dominio, no la infraestructura que un despliegue real necesitaría a su alrededor.

| Categoría | Problema | Estado |
|----------|-------|--------|
| Persistencia | Sin base de datos; el estado vive solo en memoria durante la vida del proceso | ➕ Intencional |
| Red | Sin servidor HTTP vinculado a un puerto, sin message broker, sin conexión viva con contraparte | ➕ Intencional |
| Criptografía | Sin material de clave real, sin integración HSM, sin JWS/mTLS verificado | ➕ Intencional |
| Certificación | Sin conformidad Open Finance Brasil, homologación Pix, ni certificación de marca de tarjeta | ➕ Intencional |
| Conteo de archivos | El repositorio está en 286 archivos frente a una meta original de 2.000+ | ⚠️ Abierto |
| Cobertura de traducción MT | 4 de 11 equivalencias MT⇄ISO 20022 declaradas implementadas (quedan MT101, MT103RETN, MT104, MT192, MT196, MT295 y MT900) | ⚠️ Abierto |
| Catálogo ISO 20022 | 10 de 28 tipos de mensaje catalogados implementados como clases | ⚠️ Abierto |
| Cobertura de red de tarjetas | Solo se modelan los formatos de campo privado de Mastercard y Visa | ⚠️ Abierto |
| Despliegue | Sin contenedor, sin definición de pipeline de CI incluida en este repositorio | ⚠️ Abierto |
| Pruebas de numeraire-app | El módulo de demostración CLI no tiene clase de prueba JUnit propia | ⚠️ Abierto |
| Datos de sanciones | La lógica de cribado es real; los datos de watchlist subyacentes son ilustrativos, no un feed en vivo | ➕ Intencional |
| Framework de UI | La capa de navegador deliberadamente no tiene ninguno; es una elección de diseño ya fijada | ✅ Fijo (por diseño) |

> [!TIP]
> El siguiente paso de mayor valor, según el propio relato de `ROADMAP.md` sobre la brecha
> restante, es continuar el patrón de modelado por banco y por red que ya existe para CNAB y los
> campos privados de tarjeta, extendiéndolo a los siete tipos de mensaje MT restantes y a las
> dieciocho clases de mensaje ISO 20022 restantes, en vez de añadir configuración genérica que el
> dominio ya demostró que no puede expresar estas diferencias.

---

</details>

---

<div align="center">

---

### 💰 Numeraire

*La unidad en la que se expresa todo lo demás.*

![Made with](https://img.shields.io/badge/Hecho%20con-Java%20%7C%20TypeScript%20%7C%20JavaScript-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Pruebas-1%2C126%20aprobadas-10B981?style=flat-square)
![No Framework](https://img.shields.io/badge/Infraestructura-Ninguna%2C%20por%20diseño-6A1B9A?style=flat-square)
![Roadmap](https://img.shields.io/badge/Honestidad-ROADMAP.md-FF6B35?style=flat-square)

<br/>

```
"El dinero que existe y está comprometido no es lo mismo que el dinero que no existe,
 y un libro mayor que no puede decir cuál es cuál no es un libro mayor."
```

</div>
