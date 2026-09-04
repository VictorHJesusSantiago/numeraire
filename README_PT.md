<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-README.md-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-Atual-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-README__ES.md-C60B1E?style=for-the-badge)](README_ES.md)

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
     Uma plataforma bancária essencial: livro-razão de partida dobrada,
        trilhos de pagamento brasileiros e internacionais, do zero
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![JUnit](https://img.shields.io/badge/Testes-JUnit%205.12.2-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![TypeScript](https://img.shields.io/badge/TypeScript-Node%20≥22.6-3178C6?style=for-the-badge&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Node](https://img.shields.io/badge/Executor-node%20--test-339933?style=for-the-badge&logo=nodedotjs&logoColor=white)](https://nodejs.org/)
[![JavaScript](https://img.shields.io/badge/Browser-Vanilla%20JS%20ESM-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)](https://developer.mozilla.org/)
[![License](https://img.shields.io/badge/Licença-Educacional-8B5CF6?style=for-the-badge)]()
[![Status](https://img.shields.io/badge/Status-Em%20Desenvolvimento%20Ativo-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **Um livro-razão de partida dobrada e os trilhos de pagamento ao redor dele, sem framework e sem infraestrutura.**
> Sem Spring, sem ORM, sem banco de dados, sem broker, sem container — a aritmética é o produto.

<br/>

![Files](https://img.shields.io/badge/Arquivos-286-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Testes-1%2C126-10B981?style=flat-square)
![Java Modules](https://img.shields.io/badge/Módulos%20Java-17-ED8B00?style=flat-square)
![Languages](https://img.shields.io/badge/Linguagens-Java%20%7C%20TypeScript%20%7C%20JavaScript-6A1B9A?style=flat-square)
![Currencies](https://img.shields.io/badge/Moedas-34-FF6B35?style=flat-square)

</div>

---

## 📑 Índice

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ Sistema**
- [Visão Geral](#-visão-geral)
- [Arquitetura do Sistema](#-arquitetura-do-sistema)
- [Stack Tecnológica](#-stack-tecnológica)
- [Padrões de Projeto](#-padrões-de-projeto-aplicados)
- [Estrutura do Projeto](#-estrutura-do-projeto)

**📦 Módulos**
- [Módulos do Sistema](#-módulos-do-sistema)
- [numeraire-common](#-numeraire-common--dinheiro-documentos-tempo)
- [numeraire-ledger](#-numeraire-ledger--o-livro-de-partida-dobrada)
- [numeraire-accounts](#-numeraire-accounts--saldos-bloqueios-autorização)
- [numeraire-pix](#-numeraire-pix--chaves-brcode-motivos-de-rejeição)
- [numeraire-boleto](#-numeraire-boleto--código-de-barras-linha-digitável-cnab)
- [numeraire-cards](#-numeraire-cards--luhn-detecção-de-bandeira-iso-8583)
- [numeraire-lending](#-numeraire-lending--price-sac-cet-iof)
- [numeraire-swift--numeraire-iso20022](#-numeraire-swift--numeraire-iso20022--mt-e-iso-20022)
- [numeraire-compliance--numeraire-regulatory](#-numeraire-compliance--numeraire-regulatory--triagem-e-capital)
- [services-ts](#-services-ts--a-camada-de-serviços)
- [web-js](#-web-js--internet-banking-sem-framework)

</td>
<td valign="top" width="50%">

**💼 Negócio**
- [Regras de Negócio](#-regras-de-negócio)
- [Requisitos Funcionais](#-requisitos-funcionais)
- [Requisitos Não Funcionais](#-requisitos-não-funcionais)

**📐 Design**
- [Modelo de Dados](#-modelo-de-dados)
- [Fluxos do Sistema](#-fluxos-do-sistema)
- [Sequência de Pagamento Pix](#sequência-de-pagamento-pix)
- [Ciclo de Vida do Boleto](#ciclo-de-vida-do-boleto)
- [Fluxo de Lançamento em Partida Dobrada](#fluxo-de-lançamento-em-partida-dobrada)
- [Autorização a Liquidação de Cartão](#autorização-a-liquidação-de-cartão)
- [Cálculo de CET / Amortização](#cálculo-de-cet--amortização)

**🔐 Segurança & Operações**
- [Segurança](#-segurança)
- [Instalação & Execução](#-instalação--execução)
- [Testes Automatizados](#-testes-automatizados)
- [Métricas & Monitoramento](#-métricas--monitoramento)
- [Limitações Conhecidas](#-limitações-conhecidas)

</td>
</tr>
</table>

---

</details>

## 🌟 Visão Geral

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

**Numéraire** é a palavra do economista para a unidade em que todo outro valor é expresso — é para
isso que serve um livro-razão, e é daí que vem o nome deste projeto. Numeraire é uma plataforma
bancária essencial construída do zero: um livro-razão de partida dobrada, trilhos de pagamento
brasileiros (Pix, boleto, CNAB 240, SPB), trilhos internacionais (SWIFT MT, ISO 20022, SEPA, ACH,
Fedwire), emissão de cartões (Luhn, detecção de bandeira, ISO 8583), crédito (amortização
Price/SAC, o CET, IOF), compliance (triagem de sanções, correspondência de nomes) e capital
regulatório (Basileia III, IFRS 9), tudo assentado sobre a aritmética subjacente — dinheiro como
inteiro de unidades menores, calendários de feriados, convenções de contagem de dias e dígitos
verificadores.

O projeto carrega deliberadamente **nenhum framework e nenhuma infraestrutura**: sem Spring, sem
ORM, sem banco de dados, sem message broker, sem container, sem bundler. O tipo de dinheiro, os
identificadores, os dígitos verificadores, o calendário de feriados, o livro-razão, o CRC, o
codificador EMV, o codec ISO 8583 e o leitor de XML estão todos implementados neste repositório,
porque são a coisa sendo construída. Precisa de um JDK e Node, e nada mais — nenhum acesso à rede
além de buscar o artefato JUnit, e as páginas do navegador abrem direto do sistema de arquivos como
módulos ES sem passo de build.

O código-fonte abrange três linguagens com uma divisão de trabalho deliberada: **Java** (17 módulos
Maven, 843 testes) carrega a lógica de domínio que precisa ser comprovadamente correta — o
invariante do livro-razão, os esquemas de dígito verificador, os codecs de mensagem. **TypeScript**
(`services-ts`, 235 testes) é a camada de serviços que ficaria atrás de um API gateway — um roteador,
assinatura de webhook, consentimento Open Finance, geração de remessa CNAB. **JavaScript** (`web-js`,
48 testes) é a camada de navegador — internet banking e um console de operações, escritos como
módulos ES puros sem framework e sem passo de build. Nada aqui é um stub: `ROADMAP.md` declara
claramente que todo item na lista do construído está implementado e testado, e nomeia precisamente o
que está ausente por design (persistência, uma rede, material criptográfico real, certificação) e
não por omissão.

### 🎯 Objetivos do Sistema

| Objetivo | Descrição |
|-----------|-------------|
| 📒 **Um livro-razão que não pode mentir** | `JournalEntry` não pode ser construído desbalanceado — o invariante é imposto no construtor, não reconciliado depois |
| 💰 **Dinheiro exato, sempre** | `Money` é um `long` de unidades menores e uma `CurrencyUnit`, nunca um `double` ou `BigDecimal`, com 34 moedas carregando escalas fixas |
| 🇧🇷 **Trilhos brasileiros corretos** | Chaves Pix, o BR Code e seu CRC, os dois esquemas de dígito verificador do boleto, e a virada do fator de vencimento em 2025, todos modelados com precisão |
| 🌍 **Trilhos internacionais corretos** | SWIFT MT com seus valores em vírgula decimal, XML ISO 20022, débito direto SEPA, ACH/NACHA, e tradução MT⇄ISO 20022 que reporta o que perde |
| 💳 **Emissão de cartões que sobrevive a redes reais** | Luhn, detecção de bandeira com as faixas brasileiras verificadas antes das da Visa, bitmaps ISO 8583, e dois formatos de campo privado irreconciliáveis (TLV da Mastercard, posicional da Visa) |
| 📈 **Matemática de crédito que fecha em zero** | Amortização Price e SAC cuja última parcela absorve o arredondamento, o CET resolvido por bisseção, e IOF limitado a 365 dias |
| 🛡️ **Compliance e capital** | Triagem de sanções combinando três métricas de string pelo máximo, buffers de Basileia III, e perda de crédito esperada IFRS 9 que composta em vez de multiplicar |
| 🧪 **Todo algoritmo verificado contra algo que não é ele mesmo** | Testes de propriedade sobre milhares de casos aleatórios, e parsers que verificam os próprios trailers e totais de controle de uma mensagem em vez de confiar neles |
| 🖥️ **Uma superfície utilizável sem framework** | Uma camada de serviços TypeScript e uma UI de navegador em JavaScript puro, ambas leves em dependências e testadas com o `--test` nativo do Node |

---

</details>

## 🏗️ Arquitetura do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Diagrama de Módulos

```mermaid
flowchart TB
    subgraph FOUND["🧱  FUNDAÇÃO"]
        direction LR
        COMMON["numeraire-common\n─────────────\nMoney · CurrencyUnit\nCPF/CNPJ · IBAN/BIC/ABA\nULID · calendários\nconvenções de contagem de dias"]
    end

    subgraph CORE["🏛️  LIVRO-RAZÃO & CONTAS"]
        direction LR
        LEDGER["numeraire-ledger\n─────────────\nJournalEntry · Posting\nTrialBalance\nStatementLine"]
        ACCOUNTS["numeraire-accounts\n─────────────\nBankAccount · Hold\nAuthorisation\nDeclineReason"]
    end

    subgraph BR["🇧🇷  TRILHOS BRASILEIROS"]
        direction LR
        PIX["numeraire-pix\n─────────────\nPixKey · BrCode\nRejectionReason\nDICT · Cobrança"]
        BOLETO["numeraire-boleto\n─────────────\nBarcode · LinhaDigitavel\nDueDateFactor"]
        SPB["numeraire-spb\n─────────────\nSettlementWindow\nSpecialReturn"]
    end

    subgraph INTL["🌍  TRILHOS INTERNACIONAIS"]
        direction LR
        SWIFT["numeraire-swift\n─────────────\nMT103 · MT202 · MT940"]
        ISO20["numeraire-iso20022\n─────────────\npacs/camt/pain\nMtTranslator"]
        SEPA["numeraire-sepa\n─────────────\nMandate · R-Transaction"]
        ACH["numeraire-ach\n─────────────\nNachaFile · Fedwire"]
    end

    subgraph PRODUCTS["💳  PRODUTOS"]
        direction LR
        CARDS["numeraire-cards\n─────────────\nPan · Iso8583Message\nDispute · CardLifecycle"]
        LENDING["numeraire-lending\n─────────────\nAmortizationSchedule\nCET · Iof"]
        FX["numeraire-fx\n─────────────\nFxQuote · CrossRate\nForwardPoints"]
    end

    subgraph GOV["⚖️  RISCO & GOVERNANÇA"]
        direction LR
        TREASURY["numeraire-treasury\n─────────────\nLiquidityLadder\nNostroReconciliation"]
        COMPLIANCE["numeraire-compliance\n─────────────\nSanctionsScreening\nStructuring · Velocity"]
        REGULATORY["numeraire-regulatory\n─────────────\nCapitalAdequacy\nExpectedCreditLoss"]
    end

    subgraph APP["🖥️  DEMONSTRAÇÃO"]
        DEMO["numeraire-app\n─────────────\nDemo · Main\nroteiro CLI narrado"]
    end

    subgraph SVC["⚙️  SERVIÇOS (TypeScript)"]
        direction LR
        KERNEL["packages/kernel\n─────────────\nMoney como bigint"]
        BFF["services/bff + http\n─────────────\nroteador · checagem de posse"]
        WEBHOOKS["services/webhooks\n─────────────\nHMAC · política de retry"]
        OF["services/openfinance\n─────────────\nconsentimento · FAPI"]
        CNABTS["services/cnab\n─────────────\nremessa · 5 bancos"]
        STMT["services/statements\n─────────────\nOFX · CSV"]
    end

    subgraph WEB["🌐  WEB (JavaScript, sem framework)"]
        direction LR
        MONEYIN["money-input.js\n─────────────\ncentavos ao digitar"]
        PIXKEY["pix-key.js"]
        STATEMENT["statement.js\n─────────────\nsaldo regressivo"]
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

### Camadas da Arquitetura

```mermaid
flowchart LR
    subgraph L1["🧱 Fundação"]
        A1["Money · Documents"]
        A2["Calendários · Contagem de dias"]
    end
    subgraph L2["🏛️ Núcleo de Domínio"]
        B1["Ledger · Accounts"]
        B2["Trilhos · Produtos"]
    end
    subgraph L3["⚙️ Camada de Serviços"]
        C1["Kernel TypeScript"]
        C2["BFF · webhooks · CNAB"]
    end
    subgraph L4["🌐 Apresentação"]
        D1["Páginas JS puro"]
        D2["Sem framework, sem build"]
    end

    L1 --> L2 --> L3 --> L4

    style L1 fill:#1565C0,color:#fff
    style L2 fill:#2E7D32,color:#fff
    style L3 fill:#6A1B9A,color:#fff
    style L4 fill:#BF360C,color:#fff
```

---

</details>

## 🛠️ Stack Tecnológica

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

<table>
<tr><th>Camada</th><th>Tecnologia</th><th>Versão</th><th>Propósito</th></tr>
<tr><td rowspan="4">Núcleo Java</td><td>Java</td><td>21</td><td>Nível de linguagem (<code>maven.compiler.release</code> no <code>pom.xml</code>)</td></tr>
<tr><td>Maven</td><td><code>pom</code> multi-módulo</td><td>Build e gerência de dependências entre 17 módulos</td></tr>
<tr><td>JUnit Jupiter</td><td>5.12.2</td><td>Framework de testes para os 843 testes Java</td></tr>
<tr><td>maven-surefire-plugin</td><td>3.5.3</td><td>Execução de testes</td></tr>
<tr><td rowspan="3">Camada de serviços</td><td>TypeScript</td><td>Node ≥ 22.6</td><td>Implementações de serviço em <code>services-ts/</code></td></tr>
<tr><td>Executor de testes do Node</td><td><code>node --test</code></td><td>Execução de testes nativa, sem Jest/Mocha</td></tr>
<tr><td>Type stripping do Node</td><td>nativo</td><td>Executa <code>.ts</code> diretamente, sem passo de compilação para os testes</td></tr>
<tr><td rowspan="2">Camada de navegador</td><td>JavaScript (ESM)</td><td>ES2022+</td><td><code>web-js/src</code>, carregado via <code>&lt;script type="module"&gt;</code></td></tr>
<tr><td>Sem bundler</td><td>—</td><td><code>index.html</code> e <code>admin.html</code> abrem diretamente do sistema de arquivos</td></tr>
<tr><td rowspan="2">Empacotamento</td><td>maven-jar-plugin</td><td>3.4.1</td><td>Constrói <code>numeraire-app</code> como um jar executável</td></tr>
<tr><td>groupId</td><td><code>com.numeraire</code></td><td>Coordenadas do artefato, pai <code>numeraire-parent:1.0.0</code></td></tr>
</table>

> **Nota.** Não há banco de dados, ORM, message broker, runtime de container, servidor HTTP
> vinculado a uma porta, ou framework de injeção de dependência em nenhum lugar deste repositório.
> Isso é uma decisão de design registrada em `ROADMAP.md`, não um descuido: o propósito do projeto é
> a aritmética de domínio, não a infraestrutura que uma implantação em produção eventualmente
> precisaria ao redor dela.

---

</details>

## 🎨 Padrões de Projeto Aplicados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| Padrão | Onde | Justificativa |
|---------|-------|-----------|
| Builder | `JournalEntry.Builder` (`numeraire-ledger`) | Monta os lançamentos incrementalmente e valida o invariante de balanço uma única vez em `build()`, em vez de a cada mutação |
| Objeto de valor imutável | `Money`, `Iban`, `EntryId`, `DueDateFactor` | Records e campos `final`; um valor ou um identificador com dígito verificador que pudesse mutar após a construção é fonte de deriva |
| Fábrica estática com validação | `Iban.of`, `Money.of`, `Cpf.of` | Construção e validação são um único passo — um IBAN ou CPF inválido não pode existir como objeto |
| Enum com comportamento | `RejectionReason` (`numeraire-pix`), `ResponseCode` (`numeraire-cards`) | Cada constante carrega seu próprio estágio, culpado, capacidade de nova tentativa e mensagem ao cliente, em vez de uma tabela de consulta ao lado de um código isolado |
| Strategy | `CheckDigitScheme` → `Modulo10Scheme`, `Modulo11Scheme` (`numeraire-accounts`); `DayCountConvention` → `Actual360`, `Business252`, etc. | Algoritmos por banco e por contrato são implementações intercambiáveis de uma interface, não cadeias de `if` sobre um código de banco |
| Tradutor / camada anticorrupção | `MtTranslator` (`numeraire-iso20022`) | Converte entre SWIFT MT e ISO 20022 e *retorna o que perde* em vez de truncar um campo silenciosamente |
| Parsing XML com falha rápida | `XmlParser` (`numeraire-iso20022`) | Recusa entidades externas e entrada malformada no momento do parse, em vez de produzir um objeto de mensagem parcialmente preenchido |
| Verificação baseada em propriedades | Testes de entrada aleatória em `numeraire-ledger`, `numeraire-lending`, `numeraire-fx` | Invariantes (balanço zero, nenhuma unidade menor perdida, nenhuma arbitragem) são verificados sobre milhares de casos gerados, não um punhado de exemplos |
| Despacho orientado a tabela | `Iso8583Spec`, `Schemas` (verificador de schema ISO 20022) | Definições de campo e regras de mensagem vivem como dados, então um novo campo ou tipo de mensagem é uma linha de tabela, não um novo branch |

---

</details>

## 📁 Estrutura do Projeto

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

```
numeraire/
├── 📄 pom.xml                          # POM pai do Maven, declara os 17 módulos Java
├── 📄 ROADMAP.md                       # o que está construído, o que não está, e por quê
├── 📄 README.md / README_PT.md / README_ES.md
│
├── 📂 core-java/                       # Java 21, Maven, 843 testes
│   ├── 📂 numeraire-common/            # Money, moedas, documentos, identificadores, calendários, contagem de dias
│   ├── 📂 numeraire-ledger/            # contas, lançamentos, entradas, saldos, balancete, extratos
│   ├── 📂 numeraire-accounts/          # contas de depósito, numeração, status, bloqueios, limites, autorização
│   ├── 📂 numeraire-pix/               # chaves, id fim a fim, TLV, BR Code, DICT, Cobrança, Saque/Troco
│   ├── 📂 numeraire-boleto/            # código de barras de 44 dígitos, linha digitável, fator de vencimento, registro
│   ├── 📂 numeraire-cards/             # PAN/Luhn, detecção de bandeira, ISO 8583, disputas, ciclo de vida
│   ├── 📂 numeraire-lending/           # taxas, amortização Price/SAC, liquidação antecipada, CET, IOF
│   ├── 📂 numeraire-fx/                # pares, cotações de dois lados, spreads, cruzadas, forwards, Herstatt
│   ├── 📂 numeraire-swift/             # estrutura de blocos MT, MT103, MT202 com cover, MT940/MT942
│   ├── 📂 numeraire-iso20022/          # leitor de XML seguro, pacs/camt/pain, tradução MT, verificador de schema
│   ├── 📂 numeraire-spb/               # janela de liquidação STR, devolução especial do Pix
│   ├── 📂 numeraire-sepa/              # mandato de débito direto, tipos de sequência, R-transactions
│   ├── 📂 numeraire-ach/               # arquivo NACHA, blocagem, totais de hash, códigos de devolução, Fedwire
│   ├── 📂 numeraire-treasury/          # escada de liquidez, exigibilidade de reservas, reconciliação nostro
│   ├── 📂 numeraire-compliance/        # correspondência de nomes, triagem de sanções, structuring, velocity
│   ├── 📂 numeraire-regulatory/        # capital/alavancagem Basileia III, IFRS 9, LCR, NSFR, risco operacional
│   └── 📂 numeraire-app/               # Demo.java, Main.java — a demonstração narrada em linha de comando
│
├── 📂 services-ts/                     # TypeScript em Node ≥ 22.6, 235 testes, sem passo de build
│   ├── 📄 package.json                 # "test": node --test sobre packages/*/tests e services/*/tests
│   ├── 📂 packages/
│   │   ├── 📂 kernel/                  # Money como bigint em unidades menores, tabela de moedas, formato de fio
│   │   └── 📂 http/                    # router.ts — roteamento ordenado por especificidade, sem vazar erros
│   └── 📂 services/
│       ├── 📂 bff/                     # api.ts — checagem de posse por requisição
│       ├── 📂 webhooks/                # signature.ts, delivery.ts — HMAC, política de retry
│       ├── 📂 openfinance/             # consent.ts, resources.ts, fapi.ts
│       ├── 📂 cnab/                    # record.ts, remittance.ts, occurrence.ts, banks/ (5 dialetos)
│       ├── 📂 statements/              # ofx.ts, csv.ts
│       └── 📂 notifications/           # notify.ts
│
├── 📂 web-js/                          # módulos ES puros, 48 testes, sem framework, sem bundler
│   ├── 📄 package.json                 # "test": node --test tests/*.test.js
│   ├── 📄 index.html                   # página de internet banking
│   ├── 📄 admin.html                   # console de operações, aprovação maker-checker
│   ├── 📂 src/                         # money-input.js, pix-key.js, statement.js, approval.js
│   └── 📂 tests/                       # money-input.test.js, statement.test.js, approval.test.js
│
└── (este arquivo)                      # README.md — primário; README_PT.md, README_ES.md — traduções
```

---

</details>

## 📦 Módulos do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### 🏦 numeraire-common — dinheiro, documentos, tempo

A fundação da qual todo outro módulo Java depende. `Money` (`core-java/numeraire-common/src/main/java/com/numeraire/common/money/Money.java`)
é um `long` de unidades menores pareado com uma `CurrencyUnit`; `Currencies` fixa a escala de
unidade menor para 34 moedas em vez de lê-la das tabelas de locale da JVM, porque um `100`
armazenado significa cem ienes e um real, uma diferença de cem vezes que uma leitura dependente de
locale erraria silenciosamente. `document/` contém `Cpf`, `Cnpj`, `Iban`, `Bic`, `AbaRoutingNumber`;
`time/` contém quatro calendários comerciais e seis convenções de contagem de dias, incluindo
`Business252` (BUS/252, a convenção brasileira).

| Responsabilidade | Classe | Notas |
|---|---|---|
| Dinheiro exato | `Money` | Recusa operações com perda; `Money.of("10.005", BRL)` lança exceção em vez de arredondar silenciosamente |
| Tabela de escala de moedas | `Currencies` | 34 moedas, dígitos de unidade menor fixos (JPY: 0, KWD: 3, CLF: 4) |
| Validação de IBAN | `document/Iban` | Checagem ISO 7064 mod-97-10, tabela de comprimento por país, `assemble()` calcula os dígitos verificadores |
| Documentos fiscais brasileiros | `document/Cpf`, `document/Cnpj` | Dígitos verificadores módulo-11 |
| Calendários comerciais | `time/BusinessCalendar`, `time/Easter` | Páscoa calculada ao longo de quatro séculos; alimenta as tabelas de feriados |
| Convenções de contagem de dias | `time/Actual360`, `Actual365Fixed`, `ActualActualIsda`, `Business252`, `Thirty360`, `ThirtyE360` | Seis convenções, selecionadas por tipo de contrato |

---

### 📒 numeraire-ledger — o livro de partida dobrada

`JournalEntry` (`core-java/numeraire-ledger/src/main/java/com/numeraire/ledger/JournalEntry.java`)
não pode ser construído desbalanceado: seu método estático privado `validated()` soma as unidades
menores com sinal por `CurrencyUnit` e lança `UnbalancedEntryException` nomeando a moeda exata e a
diferença exata caso o líquido de alguma moeda seja diferente de zero. Cada moeda é balanceada
independentemente, então um lançamento de câmbio com reais de um lado e dólares do outro é
representável. O livro é somente-inserção — `reversal()` constrói um novo lançamento com cada
posting invertido, em vez de mutar ou apagar o original — e os saldos são derivados do
`TrialBalance`, não armazenados ao lado dos lançamentos.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Construção de lançamento balanceado | `JournalEntry.Builder` | Valida uma única vez, em `build()`; 27 testes |
| Checagem de balanço por moeda | `JournalEntry.validated()` | `Math.addExact` protege contra overflow silencioso |
| Estorno, não exclusão | `JournalEntry.reversal(valueDate, reason)` | Deriva uma referência nova para que uma instrução de estorno reentregue seja idempotente |
| Consolidação e relatório | `TrialBalance`, `ChartOfAccounts`, `AccountCode` | Saldos por data-valor, consolidação por prefixo de código de conta |
| Visão voltada ao cliente | `StatementLine` | O que um extrato renderiza a partir dos lançamentos somente-inserção |

---

### 💼 numeraire-accounts — saldos, bloqueios, autorização

Onde saldo e *saldo disponível* divergem — a diferença entre "eu tenho o dinheiro" e "o cartão foi
recusado". `Hold` (`core-java/numeraire-accounts/src/main/java/com/numeraire/accounts/Hold.java`)
modela bloqueios de autorização de cartão (expiram após 7 dias) e bloqueios judiciais (nunca
expiram, não podem receber prazo) como casos distintos. `AccountStatus` implementa bloqueio
assimétrico: uma conta congelada por ordem judicial para de pagar mas continua recebendo.
`CheckDigitScheme` (interface) tem duas implementações, `Modulo10Scheme` e `Modulo11Scheme`,
selecionadas por banco.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Saldo disponível | `BankAccount` | Saldo menos a soma dos bloqueios ativos |
| Ciclo de vida do bloqueio | `Hold`, `HoldReason` | Bloqueios de cartão expiram; bloqueios judiciais não; bloqueios são liberados integralmente, nunca parcialmente |
| Bloqueio assimétrico | `AccountStatus` | Uma conta congelada continua recebendo enquanto os pagamentos param |
| Decisão de débito | `DebitDecision`, `DeclineReason` | Distingue saldo insuficiente de fundos bloqueados |
| Dígitos verificadores por banco | `CheckDigitScheme`, `Modulo10Scheme`, `Modulo11Scheme` | 23 testes, incluindo cobertura exaustiva de erro de um dígito e transposição sobre 2.000 contas |

---

### 🔑 numeraire-pix — chaves, BR Code, motivos de rejeição

O maior módulo por número de testes (82 testes). `RejectionReason` (`core-java/numeraire-pix/src/main/java/com/numeraire/pix/RejectionReason.java`)
modela 29 códigos derivados do ISO 20022, cada um carregando um `Stage` (`BEFORE_SETTLEMENT`,
`AFTER_SETTLEMENT`, `UNCERTAIN`), um `Fault` (de quem é a responsabilidade) e se admite nova
tentativa — `AC06` (conta bloqueada) é o exemplo mais afiado: falha *depois* da liquidação, então o
dinheiro já se moveu e uma devolução é devida, o que `requiresReturn()` e `customerMessage()`
codificam explicitamente em vez de reportar uma falha genérica. `BrCode` constrói o payload
tag-length-value EMV com `br.gov.bcb.pix`, e `Crc16` calcula CRC-16/CCITT-FALSE sobre a própria tag
e comprimento do código.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Normalização de chave | `PixKey`, `PixKeyType` | Cinco tipos de chave, normalizados para que a entrada digitada compare igual ao diretório |
| Payload BR Code / QR | `BrCode`, `Tlv`, `ParsedBrCode` | TLV EMV com o template de conta de comerciante `br.gov.bcb.pix` |
| Checksum | `Crc16` | CRC-16/CCITT-FALSE, verificado contra o valor de checagem publicado `0x29B1` |
| Idempotência | `EndToEndId` | A própria chave de idempotência do SPI; testado gerando 50.000 em um minuto, todos distintos |
| Semântica de rejeição | `RejectionReason` | 29 códigos; `requiresReturn()`, `isRetriable()`, `mayHaveDebitedPayer()`, `customerMessage()` |
| Diretório | `dict/Directory`, `dict/KeyClaim` | Reivindicações de posse e portabilidade, resolvidas por janelas de silêncio |
| Recorrente / agendado | `charge/PixCharge`, `schedule/ScheduledPix`, `withdrawal/PixWithdrawal` | Multa/juros da Cobrança, agendamento do Pix Automático, limites diurno/noturno de Saque/Troco |

---

### 🧾 numeraire-boleto — código de barras, linha digitável, virada do fator

`DueDateFactor` (`core-java/numeraire-boleto/src/main/java/com/numeraire/boleto/DueDateFactor.java`)
é a peça central do módulo: uma contagem de dias em quatro dígitos a partir da época de 7 de outubro
de 1997, faixa válida 1000–9999, que **virou de 9999 para 1000 em 22 de fevereiro de 2025** em vez
de zero (zero significa "sem data de vencimento"). `of(LocalDate)` percorre os ciclos como a
especificação exige; calcular ingenuamente `epoca + fator` sem considerar o ciclo lê todo boleto
emitido após a virada como vencido há vinte e cinco anos. `Barcode` calcula o dígito verificador
módulo-11 sobre o código de barras de 44 dígitos; `LinhaDigitavel` calcula três dígitos módulo-10
separados sobre a linha digitável de 47 dígitos — dois esquemas de dígito verificador diferentes em
um único documento.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Codificação da data de vencimento | `DueDateFactor` | Âncoras verificadas: 1000 = 3 jul 2000, 9999 = 21 fev 2025, ciclo = 9000 dias |
| Dígito verificador do código de barras | `Barcode` | Módulo-11 sobre o código de barras de 44 dígitos |
| Dígitos verificadores da linha digitável | `LinhaDigitavel`, `CheckDigits` | Três dígitos módulo-10 na representação de 47 dígitos |
| Registro | `Registration` | Fluxo de boleto registrado |
| Onde pode ser pago | `Payability` | Regra de pagabilidade, resolvida a partir do estado de registro |

---

### 💳 numeraire-cards — Luhn, detecção de bandeira, ISO 8583

137 testes, o maior módulo Java. `CardScheme` verifica as faixas numéricas da Elo **antes** das da
Visa, porque as faixas da Elo são um subconjunto das da Visa e "começa com 4 significa Visa"
desroteia um cartão Elo doméstico. `iso8583/Iso8583Message` e `Iso8583Spec` implementam o bitmap
numerado a partir do bit mais significativo do primeiro byte, campos com prefixo de comprimento
LLVAR/LLLVAR, e um bitmap secundário que aparece automaticamente quando o campo 64 ou superior é
preenchido. `network/MastercardPds` (tag-length-value) e `network/VisaPrivateFields` (posicional)
modelam os campos 48/62/63 como dois formatos genuinamente diferentes que nenhuma configuração
compartilhada reconcilia — o TLV da Mastercard sobrevive a um subelemento desconhecido e morre com
comprimento errado; o campo posicional da Visa faz o oposto.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Validação de PAN | `Pan` | Luhn contra os próprios números de teste publicados pelas bandeiras, e todo erro de um único dígito |
| Detecção de bandeira | `CardScheme` | Elo verificada antes da Visa; as faixas não são disjuntas |
| Estrutura da mensagem | `iso8583/Iso8583Message`, `Iso8583Spec`, `FieldDefinition`, `FieldType`, `LengthType` | Bitmap, LLVAR/LLLVAR, bitmap secundário acima do campo 64 |
| Semântica de resposta | `iso8583/ResponseCode`, `PosEntryMode`, `ProcessingCode`, `MerchantCategory` | Quatro disposições de resposta; fallback de modo de entrada que não transfere a responsabilidade |
| Campos privados de rede | `iso8583/network/MastercardPds`, `iso8583/network/VisaPrivateFields` | TLV vs. posicional — dois tipos, porque nenhum consegue interpretar o outro |
| Disputas | `dispute/Dispute`, `dispute/ChargebackReason`, `dispute/Authentication` | Transferência de responsabilidade 3-D Secure, códigos de motivo de chargeback, prazos do ciclo de disputa |
| Ciclo de vida | `issuing/CardLifecycle`, `issuing/CardTransaction` | Autorização, compensação e liquidação modeladas como três eventos separados |

---

### 📈 numeraire-lending — Price, SAC, CET, IOF

`AmortizationSchedule` implementa tanto o método Price (parcela constante) quanto o SAC
(amortização constante); a **última parcela absorve o arredondamento acumulado** para que o saldo
devedor feche em exatamente zero em vez de um resíduo de alguns centavos que bloqueia a baixa de
gravame. `TotalCost` calcula o CET (Custo Efetivo Total) como uma taxa interna de retorno sobre o
fluxo de caixa real, resolvida por bisseção em vez de somar tarifas à taxa nominal (o que subestima
o custo, já que uma tarifa cobrada no início é efetivamente financiada por todo o prazo do
empréstimo). `Iof` cobra o componente diário por parcela em aberto, limitado a 365 dias.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Conversão de taxa | `InterestRate` | Conversão efetiva/nominal |
| Amortização | `AmortizationSchedule`, `Instalment` | Price e SAC; 3.000 empréstimos aleatórios devem fechar em exatamente zero |
| Custo efetivo | `TotalCost` | CET por bisseção; um fluxo sem tarifas deve retornar exatamente a taxa contratual |
| Imposto | `Iof` | Componente diário limitado a 365 dias — não aplicar o teto sobretaxa qualquer empréstimo com mais de um ano |
| Saída antecipada | `Restructuring` | Liquidação antecipada com desconto de juros |
| Inadimplência | `Delinquency` | Medida a partir da parcela em atraso mais antiga |

---

### 🌍 numeraire-swift & numeraire-iso20022 — MT e ISO 20022

`SwiftAmount` (`numeraire-swift`) impõe o separador decimal em vírgula que os valores SWIFT MT
sempre usam, sem separador de milhar. `Mt940`/`Mt942` verificam que o saldo final de um extrato é
igual ao saldo inicial mais cada linha **no momento do parse**, rejeitando um que não feche em vez
de deixar uma reconciliação a jusante atribuir a discrepância à fatura errada. `MtTranslator`
(`numeraire-iso20022`) converte entre MT e ISO 20022 para quatro das onze equivalências declaradas
(pacs.008⇄MT103, pacs.009⇄MT202 com cover, camt.053⇄MT940, camt.052⇄MT942) e **retorna o que
perde** — um campo 59 do MT tem quatro linhas de 35 caracteres, e um nome de beneficiário de 140
caracteres não cabe depois de subtrair a linha de conta. `xml/XmlParser` recusa entidades externas.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Estrutura de blocos MT | `MtMessage`, `Trailer` | Estrutura de cinco blocos, campos repetidos |
| Tipos de mensagem MT | `Mt103`, `Mt202`, `Mt940`, `Mt942` | MT202 não carrega cliente; o pagamento de cobertura carrega e precisa da referência de vínculo |
| Formato de valor | `SwiftAmount` | Decimal em vírgula, sem separador de milhar, vírgula final obrigatória |
| Mensagens ISO 20022 | `Pacs008`, `Pacs002`, `Pacs004`, `Pacs009`, `Pain001`, `Camt052`, `Camt053`, `Camt054`, `Camt056`, `Camt029` | 9+ classes de mensagem; a soma de controle do `Pain001` é calculada a partir das transações, não aceita como dada |
| MT ⇄ ISO 20022 | `MtTranslator` | 4 de 11 equivalências declaradas implementadas; reporta o que se perde, não trunca silenciosamente |
| XML seguro | `xml/XmlParser`, `xml/XmlElement` | Recusa entidades externas (XXE) |
| Validação de schema | `schema/Schema`, `schema/Schemas` | Reporta toda violação, não só a primeira |

---

### 🛡️ numeraire-compliance & numeraire-regulatory — triagem e capital

`SanctionsScreening` combina similaridade Jaro-Winkler, correspondência de tokens e distância de
edição pelo **máximo**, não pela média — porque um nome reordenado pontua perto de 1,0 em
correspondência de tokens e abaixo de 0,8 em similaridade de caracteres, e a média afundaria uma
correspondência genuína abaixo do limiar. `CapitalAdequacy` implementa Basileia III onde o buffer de
conservação **não é um piso**: uma instituição abaixo dele enfrenta restrições de distribuição, não
está em infração, já que o buffer existe para ser consumido em uma retração. `ExpectedCreditLoss`
composta a probabilidade de default vitalícia em vez de multiplicá-la — 2% ao ano ao longo de 20
anos é 33,2%, não 40%, porque uma conta só pode entrar em default uma vez.

| Responsabilidade | Classe | Notas |
|---|---|---|
| Correspondência de nomes | `NameMatcher` | Jaro-Winkler + tokens + distância de edição, combinados pelo máximo |
| Triagem | `SanctionsScreening`, `SanctionedParty`, `ScreeningHit` | Limiar deliberadamente baixo — uma correspondência perdida é crime |
| Monitoramento | `monitoring/Structuring`, `monitoring/Velocity` | Structuring sobre uma janela móvel; velocity contra o próprio histórico da conta |
| Capital | `CapitalAdequacy`, `RiskWeight`, `RiskWeightedExposure` | Buffer de conservação de Basileia III como restrição de distribuição, não como mínimo |
| Risco de crédito | `ExpectedCreditLoss` | PD vitalícia do IFRS 9 composta, não multiplica |
| Liquidez | `LiquidityCoverage`, `StableFunding`, `HqlaLevel`, `OutflowCategory` | Tetos de ativo/entrada do LCR; NSFR com penalidade de oneração |
| Risco operacional | `OperationalRisk`, `MarketRisk` | Cálculo de capital por faixa marginal |

---

### ⚙️ services-ts — a camada de serviços

TypeScript em Node ≥ 22.6, executado com o `--test` e type stripping nativos do Node — sem passo de
build, sem Jest. `packages/kernel/src/money.ts` reimplementa dinheiro como unidades menores `bigint`
(o inteiro seguro do JavaScript termina em torno de 9,007e15, aproximadamente 90 trilhões de
centavos, desconfortável para um total de liquidação de um dia) e proíbe valores atravessando a
fronteira como números JSON. `services/webhooks` assina o timestamp *dentro* do payload HMAC e
compara em tempo constante; `services/cnab/src/banks/` modela cinco bancos como cinco algoritmos de
dígito verificador distintos porque se contradizem entre si (o do Itaú depende da conta, o do
Bradesco pode legitimamente ser a letra `P`, o do Banco do Brasil não existe para convênios longos).

| Pacote / Serviço | Arquivo | Notas |
|---|---|---|
| Kernel | `packages/kernel/src/money.ts`, `currency.ts` | Unidades menores `bigint`, formato de fio em string na fronteira |
| HTTP | `packages/http/src/router.ts` | Segmentos literais vencem parâmetros; parâmetros de caminho não atravessam |
| BFF | `services/bff/src/api.ts` | Checagem de posse de conta por requisição |
| Webhooks | `services/webhooks/src/signature.ts`, `delivery.ts` | HMAC com timestamp dentro do payload, rotação multi-chave, retry com jitter |
| Open Finance | `services/openfinance/src/consent.ts`, `resources.ts`, `fapi.ts` | Ciclo de vida do consentimento, APIs paginadas, registro dinâmico de cliente FAPI |
| CNAB | `services/cnab/src/record.ts`, `remittance.ts`, `occurrence.ts`, `banks/*.ts` | Cinco dialetos de banco: `itau.ts`, `bradesco.ts`, `bancodobrasil.ts`, `caixa.ts`, `santander.ts` |
| Extratos | `services/statements/src/ofx.ts`, `csv.ts` | OFX como SGML (não XML); CSV com proteção contra injeção de fórmula |
| Notificações | `services/notifications/src/notify.ts` | Templates que não podem carregar uma credencial |

---

### 🌐 web-js — internet banking sem framework

Módulos ES puros carregados diretamente por `index.html` (internet banking) e `admin.html` (um
console de operações com aprovação maker-checker), sem bundler e sem framework. `money-input.js`
renderiza um inteiro de centavos como um campo de moeda mascarado — digitar `1`, `2`, `3` produz
`R$ 0,01`, `R$ 0,12`, `R$ 1,23` — o que elimina o cursor saltitante e a vírgula decimal apagável
comuns em campos de moeda ingênuos. `statement.js` calcula seu saldo corrente **de trás para
frente** a partir do valor final já em tela, e escapa descrições em texto livre porque um pagador
Pix controla o que a linha de remessa diz.

| Arquivo | Responsabilidade | Notas |
|---|---|---|
| `src/money-input.js` | Campo de moeda | Máscara de inteiro em centavos, testado em `tests/money-input.test.js` |
| `src/pix-key.js` | Campo de chave Pix | Tratamento de entrada para os cinco tipos de chave |
| `src/statement.js` | Renderização do extrato | Saldo corrente regressivo a partir do valor final; escapa texto controlado pelo pagador |
| `src/approval.js` | Maker-checker | Fluxo de aprovação usado por `admin.html` |
| `index.html` | Página de internet banking | Sem passo de build, `<script type="module">` |
| `admin.html` | Console de operações | Superfície de aprovação maker-checker |

---

</details>

## 💼 Regras de Negócio

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Livro-razão e contas

| # | Regra | Aplicação |
|---|------|-------------|
| RN-01 | Um lançamento deve balancear dentro de cada moeda independentemente | `JournalEntry.validated()` lança `UnbalancedEntryException` nomeando a moeda e a diferença exata |
| RN-02 | Lançamentos nunca são editados ou apagados, apenas estornados | `JournalEntry.reversal()` cria um novo lançamento com cada posting invertido |
| RN-03 | Um estorno deriva uma referência nova em vez de reusar a original | Evita que a checagem de duplicidade rejeite a correção, e mantém a reentrega idempotente |
| RN-04 | Saldo disponível é o saldo menos a soma dos bloqueios ativos, não uma cifra mantida separadamente | `BankAccount` o calcula a partir do estado de `Hold` |
| RN-05 | Bloqueios de autorização de cartão expiram em 7 dias; bloqueios judiciais nunca expiram e não podem receber prazo | `Hold`, `HoldReason` |
| RN-06 | Bloqueios são liberados integralmente, nunca parcialmente | Uma liberação parcial deixaria um resíduo que nada nunca limpa |
| RN-07 | O bloqueio é assimétrico: uma conta congelada para de pagar mas continua recebendo | `AccountStatus` |
| RN-08 | Uma conta de pagamento não pode ter cheque especial; seu saldo deve ser segregado, não emprestado | `AccountKind`, `BankAccount` |

### Pix

| # | Regra | Aplicação |
|---|------|-------------|
| RN-09 | Todo motivo de rejeição declara se o dinheiro do pagador deve ser devolvido | `RejectionReason.requiresReturn()` — verdadeiro só quando o estágio da falha é `AFTER_SETTLEMENT` |
| RN-10 | Um código de rejeição não reconhecido é tratado como incerto, não como "nenhum dinheiro se moveu" | `RejectionReason.stageOf()` assume `Stage.UNCERTAIN` para códigos desconhecidos |
| RN-11 | Identificadores fim a fim devem ser únicos sob alta concorrência | Testado gerando 50.000 em um minuto, todos distintos |
| RN-12 | O CRC do BR Code cobre sua própria tag e comprimento | `Crc16`, verificado contra o valor de checagem publicado `0x29B1` |

### Boleto e cartões

| # | Regra | Aplicação |
|---|------|-------------|
| RN-13 | O fator de vencimento vira de 9999 para 1000, nunca para 0 (0 significa "sem data de vencimento") | Constantes de ciclo de `DueDateFactor` e `of(LocalDate)` |
| RN-14 | O código de barras e a linha digitável usam esquemas de dígito verificador diferentes e independentes | `Barcode` (mod-11) vs. `LinhaDigitavel`/`CheckDigits` (mod-10 × 3) |
| RN-15 | As faixas da Elo são verificadas antes das da Visa | `CardScheme` — as faixas da Elo são um subconjunto estrito das da Visa |
| RN-16 | Campos privados de Mastercard e Visa são modelados como dois tipos separados | `MastercardPds` (TLV) e `VisaPrivateFields` (posicional) — nenhum parser compartilhado consegue expressar os dois |

### Crédito, câmbio e mensageria

| # | Regra | Aplicação |
|---|------|-------------|
| RN-17 | A última parcela absorve o arredondamento para que o cronograma feche em exatamente zero | `AmortizationSchedule` |
| RN-18 | O CET é uma taxa interna de retorno, nunca tarifas somadas à taxa nominal | `TotalCost`, resolvido por bisseção |
| RN-19 | O componente diário do IOF é limitado a 365 dias | `Iof` |
| RN-20 | Um extrato MT940 ou camt.053 deve fechar no parse: final = inicial + todas as linhas | `Mt940`, `Camt053` |
| RN-21 | A tradução MT⇄ISO 20022 reporta o que descarta em vez de truncar silenciosamente | `MtTranslator` |

---

</details>

## ✅ Requisitos Funcionais

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| ID | Requisito | Prioridade | Status |
|----|-------------|----------|--------|
| RF-01 | Construir lançamentos de partida dobrada balanceados em múltiplas moedas | 🔴 Alta | ✅ Implementado |
| RF-02 | Estornar um lançamento sem editá-lo ou apagá-lo | 🔴 Alta | ✅ Implementado |
| RF-03 | Calcular um balancete e extrato por conta a partir dos lançamentos | 🔴 Alta | ✅ Implementado |
| RF-04 | Gerenciar bloqueios de conta com comportamento de expiração distinto por motivo | 🔴 Alta | ✅ Implementado |
| RF-05 | Calcular saldo disponível e autorizar ou recusar um débito | 🔴 Alta | ✅ Implementado |
| RF-06 | Normalizar e validar os cinco tipos de chave Pix | 🔴 Alta | ✅ Implementado |
| RF-07 | Construir e interpretar o BR Code com CRC-16 verificado | 🔴 Alta | ✅ Implementado |
| RF-08 | Classificar motivos de rejeição Pix por estágio de liquidação e obrigação de devolução | 🔴 Alta | ✅ Implementado |
| RF-09 | Resolver reivindicações de posse e portabilidade de chave no DICT | 🟡 Média | ✅ Implementado |
| RF-10 | Calcular multa e juros diários da Cobrança Pix | 🟡 Média | ✅ Implementado |
| RF-11 | Agendar pagamentos Pix Automático e Pix Agendado | 🟡 Média | ✅ Implementado |
| RF-12 | Calcular os dígitos verificadores do código de barras e da linha digitável do boleto | 🔴 Alta | ✅ Implementado |
| RF-13 | Resolver o fator de vencimento através de sua virada de 2025 | 🔴 Alta | ✅ Implementado |
| RF-14 | Gerar e verificar arquivos de remessa CNAB 240 contra seus próprios trailers | 🔴 Alta | ✅ Implementado |
| RF-15 | Validar um PAN via Luhn e detectar sua bandeira | 🔴 Alta | ✅ Implementado |
| RF-16 | Empacotar e desempacotar mensagens ISO 8583 com bitmaps primário e secundário | 🔴 Alta | ✅ Implementado |
| RF-17 | Interpretar campos privados de rede Mastercard e Visa | 🟡 Média | ✅ Implementado |
| RF-18 | Gerenciar o ciclo de disputa de cartão e a transferência de responsabilidade 3-D Secure | 🟡 Média | ✅ Implementado |
| RF-19 | Calcular cronogramas de amortização Price e SAC | 🔴 Alta | ✅ Implementado |
| RF-20 | Calcular o CET por bisseção e o IOF com seu teto de 365 dias | 🔴 Alta | ✅ Implementado |
| RF-21 | Cotar e converter câmbio com spreads de dois lados e taxas cruzadas | 🟡 Média | ✅ Implementado |
| RF-22 | Construir, interpretar e traduzir mensagens SWIFT MT e ISO 20022 | 🟡 Média | ✅ Implementado |
| RF-23 | Triar contrapartes contra listas de sanções com limiar ajustável | 🔴 Alta | ✅ Implementado |
| RF-24 | Calcular índices de capital de Basileia III e perda de crédito esperada IFRS 9 | 🟡 Média | ✅ Implementado |
| RF-25 | Renderizar um campo de moeda mascarado e um campo de chave Pix no navegador | 🟡 Média | ✅ Implementado |
| RF-26 | Assinar e verificar entregas de webhook com rotação de chave | 🟡 Média | ✅ Implementado |

---

</details>

## ⚡ Requisitos Não Funcionais

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| ID | Categoria | Requisito | Alvo |
|----|----------|-------------|--------|
| RNF-01 | ⚡ Desempenho | A aritmética de dinheiro não deve alocar além de um `long`/`bigint` por operação | Nenhum `BigDecimal`/`double` no caminho quente |
| RNF-02 | 🎯 Correção | A alocação de dinheiro não deve perder uma unidade menor em nenhuma divisão | Verificado sobre 20.000 valores e pesos aleatórios |
| RNF-03 | 🎯 Correção | O balancete deve totalizar exatamente zero em cada moeda | Verificado sobre 2.000 lançamentos e estornos aleatórios |
| RNF-04 | 🎯 Correção | Cronogramas de amortização devem fechar em exatamente zero | Verificado sobre 3.000 empréstimos aleatórios |
| RNF-05 | 🎯 Correção | Idas e voltas de câmbio não devem criar nem destruir valor | Verificado sobre 5.000 idas e voltas pelos dois lados de uma cotação |
| RNF-06 | 🔐 Segurança | Assinaturas de webhook devem ser comparadas em tempo constante | `services/webhooks/src/signature.ts` |
| RNF-07 | 🔐 Segurança | O parsing de XML deve recusar entidades externas | `xml/XmlParser` (ISO 20022) |
| RNF-08 | 🔐 Segurança | A exportação CSV deve se proteger contra injeção de fórmula | `services/statements/src/csv.ts` |
| RNF-09 | 🔐 Segurança | PAN e bloco PIN devem ser mascarados em qualquer log | Log de mensagens ISO 8583 |
| RNF-10 | 🧩 Portabilidade | Nenhuma dependência compilada além do JDK e JUnit para o núcleo Java | `pom.xml` — uma única dependência de teste `junit-jupiter` |
| RNF-11 | 🧩 Portabilidade | A camada de navegador deve rodar sem passo de build | `index.html`/`admin.html` carregam módulos ES diretamente |
| RNF-12 | 📏 Determinismo | Entradas idênticas devem sempre codificar para dígitos verificadores e mensagens idênticos | Testes de propriedade afirmam isso em todos os esquemas de dígito verificador |
| RNF-13 | 🧪 Testabilidade | Todo algoritmo é verificado contra uma fonte de verdade externa à implementação | Vetores de teste publicados, valores de registro ISO, identidades aritméticas |
| RNF-14 | 📚 Manutenibilidade | Cada módulo Java tem uma responsabilidade única e declarada, e depende só de `numeraire-common` e, quando necessário, de `numeraire-ledger`/`numeraire-accounts` | Lista de módulos do `pom.xml` e estrutura de pacotes |
| RNF-15 | ⏱️ Concorrência | A geração de identificador fim a fim deve ser livre de colisão sob carga em rajada | 50.000 gerados em um minuto, todos distintos |
| RNF-16 | 🌍 Internacionalização | O tratamento de moeda deve ser correto para moedas de zero, dois, três e quatro decimais simultaneamente | Tabela `Currencies` (JPY, a maioria das moedas ISO, KWD, CLF) |

---

</details>

## 🗄️ Modelo de Dados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

Não há banco de dados neste repositório; o modelo de persistência do livro-razão é **objetos em
memória com uma API somente-inserção**. O diagrama entidade-relacionamento abaixo modela a forma de
domínio que `Ledger`, `JournalEntry`, `Posting` e `BankAccount` expressam em código — a forma que um
schema assumiria se este projeto adicionasse um armazenamento, o que `ROADMAP.md` declara
claramente que não faz, deliberadamente.

### Diagrama Entidade-Relacionamento

```mermaid
erDiagram
    LEDGER_ACCOUNT ||--o{ POSTING : "recebe"
    JOURNAL_ENTRY ||--|{ POSTING : "contém"
    JOURNAL_ENTRY ||--o| JOURNAL_ENTRY : "estorna"
    BANK_ACCOUNT ||--|| LEDGER_ACCOUNT : "mapeia para"
    BANK_ACCOUNT ||--o{ HOLD : "carrega"
    BANK_ACCOUNT ||--o{ CARD_TRANSACTION : "autoriza"
    CARD_TRANSACTION ||--o| DISPUTE : "pode gerar"

    LEDGER_ACCOUNT {
        string accountCode PK "consolidação por prefixo"
        string accountType "ativo/passivo/patrimônio/receita/despesa"
    }
    JOURNAL_ENTRY {
        string entryId PK "EntryId, baseado em ULID"
        date valueDate "conta para juros e período"
        datetime recordedAt "quando o sistema soube disso"
        string reference "id externo: id fim a fim Pix, trace de cartão"
        string reverses FK "EntryId do original, se for um estorno"
    }
    POSTING {
        string entryId FK
        string accountCode FK
        string side "DEBIT ou CREDIT"
        long minorUnits "valor com sinal, inteiro"
        string currency "código ISO 4217"
        string narrative "descrição de linha opcional"
    }
    BANK_ACCOUNT {
        string accountNumber PK "agência + conta + dígito verificador"
        string kind "conta corrente / conta de pagamento"
        string status "estado de bloqueio assimétrico"
    }
    HOLD {
        string holdId PK
        string reason "CARD_AUTHORISATION / JUDICIAL"
        long minorUnits "valor bloqueado"
        date expiresAt "nulo para bloqueios judiciais"
    }
    CARD_TRANSACTION {
        string traceNumber PK
        string pan "mascarado em qualquer log"
        string processingCode
        string responseCode
    }
    DISPUTE {
        string disputeId PK
        string chargebackReason FK
        date deadline "janela do ciclo de disputa"
    }
```

### Estruturas em memória e formatos de fio

| Estrutura / Formato | Mantido ou produzido por | Notas |
|-----------|---------|-------|
| Lista de lançamentos somente-inserção | `Ledger` | Nenhuma operação de atualização ou exclusão existe no tipo |
| Mapa de saldo por moeda | `JournalEntry.validated()` | Descartado após a checagem de balanço |
| Lista de bloqueios ativos | `BankAccount` | Percorrida para calcular o saldo disponível em cada consulta |
| BR Code | `numeraire-pix` | String TLV EMV, template `br.gov.bcb.pix`, trailer CRC-16 |
| CNAB 240 | `numeraire-boleto`, `services/cnab` | Registros de largura fixa, contagens e totais autoverificados |
| ISO 8583 | `numeraire-cards` | Mensagem com prefixo de bitmap, campos LLVAR/LLLVAR |
| SWIFT MT | `numeraire-swift` | Estrutura de texto em cinco blocos, valores em vírgula decimal |
| ISO 20022 | `numeraire-iso20022` | XML, somas de controle calculadas a partir do conteúdo, não aceitas como dadas |

---

</details>

## 🔄 Fluxos do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Sequência de Pagamento Pix

```mermaid
sequenceDiagram
    autonumber
    participant Payer as 🙍 Pagador
    participant PSP1 as 🏦 PSP do Pagador
    participant SPI as 🏛️ SPI (Banco Central)
    participant PSP2 as 🏦 PSP do Recebedor
    participant Payee as 🙎 Recebedor

    Payer->>PSP1: Escaneia BR Code (BrCode.parse)
    PSP1->>PSP1: Valida CRC-16 (Crc16)
    PSP1->>PSP1: Checa saldo disponível (BankAccount)
    alt Saldo insuficiente ou bloqueado
        PSP1-->>Payer: RejectionReason (AM04 / SL02), BEFORE_SETTLEMENT
    else Fundos disponíveis
        PSP1->>SPI: Envia com EndToEndId
        SPI->>PSP2: Roteia para a instituição do recebedor
        alt Conta do recebedor bloqueada/encerrada
            PSP2-->>SPI: AC06 / AC07, AFTER_SETTLEMENT
            SPI-->>PSP1: Devolução devida (requiresReturn=true)
            PSP1-->>Payer: "Debitado, será reembolsado"
        else Liquida
            PSP2->>Payee: Credita a conta (JournalEntry)
            PSP2-->>SPI: Confirmação
            SPI-->>PSP1: Confirmação
            PSP1-->>Payer: Comprovante de "Pago"
        end
    end
```

### Ciclo de Vida do Boleto

```mermaid
stateDiagram-v2
    [*] --> Registered: Registro criado
    Registered --> AwaitingPayment: Código de barras + linha digitável emitidos
    AwaitingPayment --> Paid: Pagamento corresponde ao ciclo do DueDateFactor
    AwaitingPayment --> Overdue: data-valor ultrapassa o vencimento
    Overdue --> Paid: Pagamento em atraso aceito
    Overdue --> Cancelled: Cancelamento instruído
    AwaitingPayment --> Cancelled: Cancelamento instruído
    Paid --> [*]
    Cancelled --> [*]

    note right of AwaitingPayment
        DueDateFactor resolvido para o
        ciclo mais próximo da data de leitura,
        porque 1000 significa tanto
        3 jul 2000 quanto 22 fev 2025
    end note
```

### Fluxo de Lançamento em Partida Dobrada

```mermaid
flowchart TD
    START(["Chamador monta JournalEntry.Builder"]) --> POST["debit() / credit() por conta"]
    POST --> BUILD["build() invocado"]
    BUILD --> GROUP["validated(): soma minorUnits com sinal por CurrencyUnit"]
    GROUP --> CHECK{"toda moeda com líquido == 0?"}
    CHECK -->|Não| THROW["lança UnbalancedEntryException\nnomeia moeda + diferença exata"]
    CHECK -->|Sim| ENTRY["JournalEntry construído, imutável"]
    ENTRY --> LEDGER["Ledger.record(entry)"]
    LEDGER --> TB["TrialBalance recalculado a partir de todos os lançamentos"]
    TB --> STMT["StatementLine renderizado por conta"]
    THROW --> REJECT(["Chamador precisa corrigir os postings e tentar de novo"])

    style START fill:#1565C0,color:#fff
    style THROW fill:#BF360C,color:#fff
    style ENTRY fill:#2E7D32,color:#fff
```

### Autorização a Liquidação de Cartão

```mermaid
sequenceDiagram
    autonumber
    participant Card as 💳 Portador do cartão
    participant Merch as 🏪 Lojista
    participant Iss as 🏦 Emissor (numeraire-cards)
    participant Ledger as 📒 numeraire-ledger

    Card->>Merch: Apresenta o PAN
    Merch->>Iss: ISO 8583 0100 (Requisição de Autorização)
    Iss->>Iss: Pan.isValid() — checagem Luhn
    Iss->>Iss: CardScheme.detect() — Elo antes da Visa
    Iss->>Iss: Checagem de saldo disponível (BankAccount)
    alt Recusado
        Iss-->>Merch: 0110 com ResponseCode (recusa)
    else Aprovado
        Iss->>Ledger: Bloqueio criado (CARD_AUTHORISATION, expira em 7 dias)
        Iss-->>Merch: 0110 Aprovado
        Note over Iss,Ledger: CardTransaction: evento de autorização
        Merch->>Iss: Arquivo de compensação (lote)
        Iss->>Ledger: Bloqueio liberado, JournalEntry lançado
        Note over Iss,Ledger: CardTransaction: evento de compensação
        Iss->>Ledger: JournalEntry de liquidação (emissor <-> bandeira)
        Note over Iss,Ledger: CardTransaction: evento de liquidação
    end
```

### Cálculo de CET / Amortização

```mermaid
flowchart TD
    START(["Principal, taxa, prazo, tarifas do empréstimo"]) --> SCHED{"Price ou SAC?"}
    SCHED -->|Price| PRICE["Parcela constante"]
    SCHED -->|SAC| SAC["Amortização constante"]
    PRICE --> LAST["Última parcela absorve\no arredondamento acumulado"]
    SAC --> LAST
    LAST --> ZERO{"Saldo == 0 exatamente?"}
    ZERO -->|Não| BUG["Falha de teste: é um defeito,\nnão um resíduo de arredondamento"]
    ZERO -->|Sim| BISECT["TotalCost: resolve TIR por bisseção\nsobre o fluxo de caixa real"]
    BISECT --> CET["CET"]

    style START fill:#1565C0,color:#fff
    style BUG fill:#BF360C,color:#fff
    style CET fill:#2E7D32,color:#fff
```

---

</details>

## 🔐 Segurança

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Controles Implementados

| Controle | Implementação | Efeito |
|---------|-----------------|--------|
| Comparação de assinatura em tempo constante | `services/webhooks/src/signature.ts` | Previne ataques de timing contra a verificação HMAC |
| Timestamp assinado dentro do payload | `services/webhooks/src/signature.ts` | Uma assinatura capturada não pode ser reproduzida contra outro timestamp |
| Verificação multi-chave | `services/webhooks/src/signature.ts` | Rotação de chave tem uma janela de sobreposição segura |
| Recusa de entidade externa em XML | `numeraire-iso20022/xml/XmlParser` | Recusa resolver entidades externas ao interpretar mensagens pacs/camt/pain |
| Mascaramento de PAN e bloco PIN | Log ISO 8583 do `numeraire-cards` | Dados sensíveis de cartão nunca aparecem por inteiro em uma linha de log |
| Proteção contra injeção de fórmula em CSV | `services/statements/src/csv.ts` | Neutraliza `=`, `+`, `-`, `@` no início sem quebrar valores negativos legítimos |
| Notificações sem credencial | `services/notifications/src/notify.ts` | Templates são estruturalmente incapazes de embutir senha ou token |
| Escape de descrição nos extratos | `web-js/src/statement.js` | Um pagador Pix controla a linha de remessa; ela é escapada antes de renderizar |
| Checagem de posse por requisição | `services/bff/src/api.ts` | Toda requisição é checada contra a conta dona do recurso, não apenas autenticada |
| Fluxo Open Finance alinhado ao FAPI | `services/openfinance/src/fapi.ts` | Algoritmo obtido do registro (não do token), audiência e janela de validade checadas, PKCE imposto |

### Limitações de Segurança Conhecidas

> [!WARNING]
> Este projeto não tem material criptográfico real, integração com HSM, ou terminação mTLS. Ele
> verifica as *regras* que um sistema seguro deve satisfazer; não implementa a infraestrutura de
> transporte ou custódia de chaves que tornaria essas regras aplicáveis em produção.

| Limitação | Risco | Caminho de mitigação |
|------------|------|------------------|
| Nenhuma verificação de assinatura JWS contra chaves reais | Um token forjado passaria pelas checagens estruturais em `fapi.ts` | Integrar um HSM ou um serviço gerenciado de gestão de chaves antes de qualquer implantação real |
| Nenhum mTLS | Nada aqui termina ou verifica um certificado de cliente | Terminar mTLS em um gateway real na frente da camada de serviços |
| Nenhum log de auditoria persistente | Um livro-razão em memória não pode ser reproduzido forensicamente após reiniciar o processo | Adicionar um armazenamento somente-inserção à prova de adulteração como primeira peça de infraestrutura real |
| Nenhum rate limiting no roteador BFF | `packages/http/src/router.ts` ordena rotas mas não estrangula | Adicionar uma camada de token-bucket no gateway |
| Limiar de triagem de sanções é ilustrativo | Uma implantação em produção precisa ajustá-lo contra uma watchlist real e um orçamento de falso positivo | Calibrar o limiar de `SanctionsScreening` com validação de compliance antes de usar |
| Nenhuma gestão de segredos | Qualquer material de chave usado nos testes é inline e não é de produção | Externalizar para um cofre antes de conectar a um trilho real |
| O PAN do cartão é uma `String` Java em memória | Não fica em um buffer mutável e zerável | Mover para um array de bytes apagável se isso virar um emissor real |

---

</details>

## 🚀 Instalação & Execução

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Pré-requisitos

```bash
# Java 21 ou mais recente
java -version

# Node 22.6 ou mais recente (para services-ts e web-js)
node --version

# Não é preciso ter o Maven pré-instalado se usar o wrapper;
# um Maven de sistema funciona igualmente bem
mvn -version
```

### Build

```bash
# A partir da raiz do repositório -- constrói os 17 módulos Java
mvn -o test

# Empacota a aplicação de demonstração em um jar executável
mvn -o package -DskipTests
```

### Execução

```bash
# Roda a demonstração narrada em linha de comando (Pix, livro-razão, recusas)
java -jar core-java/numeraire-app/target/numeraire.jar demo

# Serviços TypeScript -- sem passo de build, roda .ts diretamente
cd services-ts
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# Checagem de tipos sem gerar saída
npm run typecheck

# Camada de navegador -- sem bundler
cd ../web-js
node --test "tests/*.test.js"
# depois abra index.html (internet banking) ou admin.html (console de operações)
# diretamente em um navegador -- ambos carregam módulos ES sem precisar de servidor
```

### Alvos & Scripts

| Comando | Local | Efeito |
|---------|----------|--------|
| `mvn -o test` | raiz do repo | Roda os 843 testes JUnit nos 17 módulos |
| `mvn -o package -DskipTests` | raiz do repo | Constrói `numeraire-app/target/numeraire.jar` |
| `npm test` | `services-ts/` | `node --test` sobre `packages/*/tests` e `services/*/tests` |
| `npm run typecheck` | `services-ts/` | `tsc --noEmit` |
| `npm test` | `web-js/` | `node --test tests/*.test.js` |

### Configuração de Build

| Configuração | Valor | Fonte |
|---------|-------|--------|
| Release Java | 21 | `pom.xml` → `maven.compiler.release` |
| Versão do JUnit | 5.12.2 | `pom.xml` → propriedade `junit.version` |
| Plugin Surefire | 3.5.3 | `pom.xml` `pluginManagement` |
| Plugin Jar | 3.4.1 | `pom.xml` `pluginManagement` |
| Piso do engine Node | ≥ 22.6 | `services-ts/package.json` → `engines.node` |
| Tipo de módulo | ESM (`"type": "module"`) | tanto `services-ts/package.json` quanto `web-js/package.json` |

---

</details>

## 🧪 Testes Automatizados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Arquitetura de Testes

```mermaid
flowchart LR
    subgraph JAVA["☕ Java — JUnit 5, 843 testes"]
        J1["Testes unitários\npor classe"]
        J2["Testes de propriedade\ninvariantes com entrada aleatória"]
        J3["Testes de vetor\nvalores de checagem publicados"]
    end
    subgraph TS["🟦 TypeScript — node --test, 235 testes"]
        T1["Testes unitários\npor serviço"]
        T2["Testes de formato de fio\nmoney/currency do kernel"]
    end
    subgraph JS["🟨 JavaScript — node --test, 48 testes"]
        S1["Testes unitários adjacentes ao DOM\nmascaramento, escape"]
    end

    J1 & J2 & J3 --> RESULT["código de saída de mvn -o test"]
    T1 & T2 --> RESULT2["código de saída de npm test"]
    S1 --> RESULT3["código de saída de npm test"]

    style JAVA fill:#1565C0,color:#fff
    style TS fill:#2E7D32,color:#fff
    style JS fill:#6A1B9A,color:#fff
```

### Suítes de Teste por Módulo (Java, 843 testes no total)

| Módulo | Testes | Foco |
|--------|-------|-------|
| `numeraire-common` | 53 | Money, 34 moedas, CPF/CNPJ/IBAN/BIC/ABA, ULID, calendários, contagem de dias |
| `numeraire-ledger` | 27 | Lançamentos balanceados, livro somente-inserção, estornos, balancete |
| `numeraire-accounts` | 23 | Bloqueios, bloqueio assimétrico, esquemas de dígito verificador |
| `numeraire-pix` | 82 | Motivos de rejeição, normalização de chave, BR Code, DICT, Cobrança, Saque/Troco |
| `numeraire-boleto` | 36 | Código de barras, linha digitável, virada do fator de vencimento, pagabilidade |
| `numeraire-cards` | 137 | Luhn, detecção de bandeira, ISO 8583, campos privados, disputas, ciclo de vida |
| `numeraire-lending` | 56 | Price/SAC, CET, IOF, inadimplência, provisionamento |
| `numeraire-fx` | 35 | Cotações, spreads, cruzadas, forwards, risco de Herstatt |
| `numeraire-swift` | 47 | Estrutura de blocos MT, MT103/MT202/MT940 |
| `numeraire-iso20022` | 119 | pacs/camt/pain, tradução MT, verificador de schema |
| `numeraire-spb` | 29 | Janela de liquidação STR, devolução especial do Pix |
| `numeraire-sepa` | 33 | Dormência de mandato, tipos de sequência, R-transactions |
| `numeraire-ach` | 46 | Blocagem NACHA, totais de hash, códigos SEC, Fedwire |
| `numeraire-treasury` | 20 | Escada de liquidez, exigibilidade de reservas, nostro |
| `numeraire-compliance` | 35 | Correspondência de nomes, triagem, structuring, velocity |
| `numeraire-regulatory` | 65 | Basileia III, IFRS 9, LCR, NSFR, risco operacional |
| `numeraire-app` | — | Só demonstração, sem classe de teste dedicada |

### Suítes TypeScript e JavaScript

| Suíte | Testes | Foco |
|-------|-------|-------|
| `services/cnab` | 93 | Cinco dialetos de banco, arquivo de remessa, códigos de ocorrência/devolução |
| `services/openfinance` | 56 | Ciclo de vida do consentimento, recursos, FAPI |
| `packages/http` + `services/bff` | 19 | Especificidade do roteador, checagem de posse |
| `services/webhooks` | 17 | HMAC, política de retry |
| `services/statements` | 17 | OFX SGML, proteção CSV |
| `services/notifications` | 19 | Templates sem credencial |
| `packages/kernel` | 14 | Dinheiro `bigint`, tabela de moedas |
| `web-js` | 48 | Campo de moeda, campo de chave Pix, extrato, maker-checker |

### Rodando os Testes

```bash
# Todos os testes Java, 17 módulos
mvn -o test

# Um único módulo
mvn -o test -pl core-java/numeraire-pix

# Todos os testes TypeScript
cd services-ts && node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# Todos os testes JavaScript
cd web-js && node --test "tests/*.test.js"
```

### Checklist de Aceitação Manual

| # | Checagem | Resultado Esperado |
|---|-------|------------------|
| 1 | Rodar `mvn -o test` na raiz do repo | Todos os 843 testes passam, build com sucesso |
| 2 | Rodar o jar de demonstração | O roteiro narrado termina com balancete zero |
| 3 | Alimentar o validador de IBAN com os próprios exemplos do registro ISO 13616 | Cada um valida e seus dígitos verificadores recalculam de forma idêntica |
| 4 | Codificar um boleto vencendo em 22 fev 2025 e outro em 3 jul 2000 | Ambos produzem o fator `1000`; só o contexto da data de leitura os desambigua |
| 5 | Abrir `index.html` em um navegador sem servidor rodando | A página carrega e o campo de moeda mascara a entrada corretamente |
| 6 | Abrir `admin.html` e submeter uma aprovação | O fluxo maker-checker exige um segundo aprovador antes de concluir |
| 7 | Rodar `npm test` em `services-ts` | Todos os 235 testes passam |
| 8 | Rodar `npm test` em `web-js` | Todos os 48 testes passam |

---

</details>

## 📊 Métricas & Monitoramento

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Métricas do Código

| Métrica | Valor | Fonte |
|--------|-------|--------|
| Total de arquivos (Java + TS + JS + config + docs) | 286 | Varredura do repositório |
| Total de testes automatizados | 1.126 | `843` Java + `235` TypeScript + `48` JavaScript |
| Módulos Maven Java | 17 (18 contando `numeraire-app` como entregável distinto) | `pom.xml` `<modules>` |
| Arquivos-fonte Java (excluindo testes) | ~140 | `core-java/*/src/main/java` |
| Arquivos-fonte TypeScript | ~24 | `services-ts/**/*.ts` (excluindo testes) |
| Arquivos-fonte JavaScript | 4 | `web-js/src/*.js` |
| Moedas modeladas | 34 | `Currencies` |
| Códigos de rejeição Pix modelados | 29 | `RejectionReason` |
| Convenções de contagem de dias | 6 | `numeraire-common/time` |
| Classes de mensagem ISO 20022 | 10 | `numeraire-iso20022` |
| Dialetos de banco CNAB | 5 | `services-ts/services/cnab/src/banks` |

### Sinais de Runtime (o que uma implantação real precisaria observar)

| Sinal | De onde viria | Por que importa |
|--------|---------------------------|-----------------|
| Balancete por moeda | `TrialBalance` | Deve ser exatamente zero; qualquer desvio indica um defeito, não ruído a suavizar |
| Taxa de rejeição Pix por `Stage` | Classificação de `RejectionReason` | Uma taxa `AFTER_SETTLEMENT` crescente significa volume de devolução crescendo, não só falhas |
| Distribuição do CET entre empréstimos emitidos | `TotalCost` | Sinal de divulgação regulatória e de risco de portfólio |
| Latência entre bloqueio e liberação | `Hold` / `AccountStatus` | Bloqueios de cartão devem liberar até o prazo de 7 dias |
| Eventos de perda na tradução MT/ISO 20022 | `MtTranslator` | Toda perda reportada é um sinal de qualidade de dados para o sistema remetente |
| Taxa de retry de entrega de webhook | `services/webhooks/delivery.ts` | Uma taxa de retry crescente sinaliza um receptor falhando antes de ser reportado |

### Comandos de Diagnóstico

```bash
# Contar anotações @Test (uma aproximação da contagem de testes)
grep -rho "@Test" core-java | wc -l

# Rodar os testes de um módulo com saída detalhada
mvn -o test -pl core-java/numeraire-ledger -Dsurefire.printSummary=true

# Listar os módulos Maven declarados
grep '<module>' pom.xml
```

### Códigos de Resultado Padronizados

| Família de código | Significado | Exemplo |
|-------------|---------|---------|
| Códigos de motivo externos ISO 20022 | Por que uma mensagem foi rejeitada ou devolvida | `ReasonCode` (`numeraire-iso20022`) |
| Motivos de rejeição Pix | Códigos de quatro caracteres derivados do ISO 20022 | `RejectionReason` (`numeraire-pix`) |
| Códigos de resposta ISO 8583 | Disposição de autorização de cartão | `ResponseCode` (`numeraire-cards`) |
| Códigos de devolução NACHA | Por que um lançamento ACH foi devolvido | `ReturnCode` (`numeraire-ach`) |
| R-transactions SEPA | Reject / Return / Refund / Reversal / Refusal | `RTransaction` (`numeraire-sepa`) |
| Códigos de ocorrência CNAB | Por que um registro ou pagamento de boleto foi rejeitado | `services/cnab/src/occurrence.ts` |

---

</details>

## ⚠️ Limitações Conhecidas

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

> [!IMPORTANT]
> `ROADMAP.md` é a fonte autoritativa para esta seção. Toda limitação listada ali está **ausente por
> design**, não por omissão — o propósito declarado do projeto é a aritmética de domínio, não a
> infraestrutura que uma implantação real precisaria ao redor dela.

| Categoria | Problema | Status |
|----------|-------|--------|
| Persistência | Sem banco de dados; o estado vive apenas em memória pela vida do processo | ➕ Intencional |
| Rede | Sem servidor HTTP vinculado a uma porta, sem message broker, sem conexão viva com contraparte | ➕ Intencional |
| Criptografia | Sem material de chave real, sem integração HSM, sem JWS/mTLS verificado | ➕ Intencional |
| Certificação | Sem conformidade Open Finance Brasil, homologação Pix, ou certificação de bandeira de cartão | ➕ Intencional |
| Contagem de arquivos | O repositório está em 286 arquivos contra uma meta original de 2.000+ | ⚠️ Aberto |
| Cobertura de tradução MT | 4 de 11 equivalências MT⇄ISO 20022 declaradas implementadas (restam MT101, MT103RETN, MT104, MT192, MT196, MT295 e MT900) | ⚠️ Aberto |
| Catálogo ISO 20022 | 10 de 28 tipos de mensagem catalogados implementados como classes | ⚠️ Aberto |
| Cobertura de rede de cartão | Só os formatos de campo privado de Mastercard e Visa são modelados | ⚠️ Aberto |
| Implantação | Sem container, sem definição de pipeline de CI commitada neste repositório | ⚠️ Aberto |
| Testes do numeraire-app | O módulo de demonstração CLI não tem classe de teste JUnit própria | ⚠️ Aberto |
| Dados de sanções | A lógica de triagem é real; os dados de watchlist subjacentes são ilustrativos, não um feed ao vivo | ➕ Intencional |
| Framework de UI | A camada de navegador propositalmente não tem nenhum; é uma escolha de design já fixada | ✅ Fixo (por design) |

> [!TIP]
> O próximo passo de maior valor, segundo a própria conta do `ROADMAP.md` sobre a lacuna restante, é
> continuar o padrão de modelagem por banco e por rede que já existe para o CNAB e os campos
> privados de cartão — estendendo-o aos sete tipos de mensagem MT restantes e às dezoito classes de
> mensagem ISO 20022 restantes, em vez de adicionar configuração genérica que o domínio já demonstrou
> não conseguir expressar essas diferenças.

---

</details>

---

<div align="center">

---

### 💰 Numeraire

*A unidade em que tudo o mais é expresso.*

![Made with](https://img.shields.io/badge/Feito%20com-Java%20%7C%20TypeScript%20%7C%20JavaScript-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Testes-1%2C126%20passando-10B981?style=flat-square)
![No Framework](https://img.shields.io/badge/Infraestrutura-Nenhuma%2C%20por%20design-6A1B9A?style=flat-square)
![Roadmap](https://img.shields.io/badge/Honestidade-ROADMAP.md-FF6B35?style=flat-square)

<br/>

```
"Dinheiro que existe e está comprometido não é o mesmo que dinheiro que não existe —
 e um livro-razão que não consegue dizer qual é qual não é um livro-razão."
```

</div>
