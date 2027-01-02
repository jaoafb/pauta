# pauta 2.0

Aplicativo Android nativo para organização acadêmica pessoal — **offline-first**, sem login, sem servidor próprio e sem integração/scraping com portais institucionais.

> **Status:** `v2.0.0` (`versionCode 1`) — fundação independente, Design System aprovado, Motion Design 1.0.1, Fase 02, Fase 02.1 e **Fase 02.2 + Importação local de documentos acadêmicos (SIGAA/UFRN)** implementados e validados na suíte automatizada.

---

## Princípios de produto

- **Foco e simplicidade:** quatro destinos principais (`Início`, `Disciplinas`, `Calendário`, `Histórico`), sem abas extras de utilidade nem dashboards ornamentais.
- **100% local e offline:** todos os dados acadêmicos, o calendário institucional embarcado e as preferências ficam apenas no dispositivo. O app complementa a rotina pessoal sem substituir o sistema oficial da universidade.
- **Precisão e honestidade de dados:** cálculos com `BigDecimal` na camada de domínio; ausência de dado (`null`) é distinta de `0,0`; datas oficiais não publicadas e indicadores dependentes de dados populacionais não são inventados.
- **Controle e recuperação:** ações destrutivas exigem confirmação, exclusões de faltas, avaliações, estudos e alterações pontuais de aula suportam **Desfazer por ID/snapshot exato**, e restaurações de backup utilizam prévia, snapshot prévio opcional e journal de recuperação.

---

## Stack e versões

| Tecnologia | Versão |
| --- | --- |
| Kotlin / Kotlin Serialization | `2.0.21` / `1.7.3` |
| Gradle (Kotlin DSL) | `8.11.1` |
| Android Gradle Plugin | `8.7.3` |
| KSP | `2.0.21-1.0.28` |
| `minSdk` / `targetSdk` / `compileSdk` | `26` / `35` / `35` |
| Java (source/target) | `17` |
| Jetpack Compose BOM | `2024.12.01` |
| Navigation Compose | `2.8.5` |
| Lifecycle / ViewModel | `2.8.7` |
| Activity Compose | `1.9.3` |
| Core SplashScreen | `1.0.1` |
| Room (schemas exportados v1–v3, migrações não destrutivas) | `2.6.1` |
| DataStore (Preferences) | `1.1.1` |
| Coroutines | `1.9.0` |
| PDFBox Android (extração local offline de PDF) | `2.0.27.0` |
| Testes (JUnit / Robolectric / Test Core) | `4.13.2` / `4.14.1` / `1.6.1` |

---

## Estrutura do projeto

```text
app/
├── schemas/                         # Esquemas Room exportados (v1, v2 e v3)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml      # Sem permissões INTERNET/CAMERA/NOTIFICATIONS
    │   ├── assets/licenses/         # Licenças OFL das fontes locais
    │   ├── resources/ufrn/          # Catálogo offline oficial UFRN 2027 (JSON datado)
    │   ├── res/
    │   │   ├── drawable/            # Ícones vetoriais e símbolo Encontro
    │   │   ├── font/                # Bricolage Grotesque e Manrope (variáveis, offline)
    │   │   ├── mipmap-anydpi-v26/   # Launcher adaptativo e monocromático
    │   │   ├── values/              # Tema claro, cores e strings
    │   │   ├── values-night/        # Tema escuro
    │   │   ├── values-v27/          # Barra de navegação clara
    │   │   └── values-night-v27/    # Barra de navegação escura
    │   └── java/app/pauta/
    │       ├── PautaApplication.kt  # Startup, fast-path de recuperação e sync institucional
    │       ├── MainActivity.kt      # Edge-to-edge e SplashScreen API
    │       ├── di/                  # AppContainer (injeção manual)
    │       ├── domain/              # Kotlin puro (sem imports Android)
    │       │   ├── backup/          # Formato JSON versionado (v1/v2/v3), SHA-256 e validação
    │       │   ├── error/           # Erros tipados de domínio
    │       │   ├── model/           # Entidades e estruturas derivadas
    │       │   ├── repository/      # Contratos de repositório e transação
    │       │   ├── rules/           # Regras acadêmicas, simulador, recorrência e agenda
    │       │   ├── service/         # Casos de uso transacionais
    │       │   └── time/            # TimeProvider injetável
    │       ├── data/                # Implementações locais
    │       │   ├── backup/          # BackupService (SAF), RestoreJournal e RecoveryGate
    │       │   ├── institutional/   # Loader e sincronização offline do catálogo UFRN
    │       │   ├── local/           # PautaDatabase (v3), DAOs, entidades, converters e mappers
    │       │   ├── preferences/     # DataStorePreferencesRepository
    │       │   └── repository/      # RoomPautaRepository e RoomTransactionRunner
    │       └── ui/                  # Jetpack Compose + MVVM
    │           ├── PautaApp.kt      # NavHost e barra inferior flutuante
    │           ├── AppViewModelProvider.kt
    │           ├── theme/           # 19 tokens semânticos, tipografia e temas
    │           ├── motion/          # Tokens, curvas, hápticos e política de movimento reduzido
    │           ├── common/          # Formatadores pt-BR
    │           ├── components/      # Barra inferior, botões, campos, headers, sheets
    │           ├── home/            # Início
    │           ├── courses/         # Disciplinas, simulador de médias e detalhe
    │           ├── calendar/        # Calendário (Mês/Semana/Grade), filtros e alterações pontuais
    │           ├── history/         # Histórico, indicadores e detalhe de semestre
    │           └── preferences/     # Preferências e backup/restauração local
    └── test/java/app/pauta/
        ├── common/                  # Testes de formatadores pt-BR
        ├── domain/                  # Testes unitários de regras, simulador, filtros e grade
        ├── data/                    # Testes Robolectric + Room (migração v1→v3, backup v1/v2/v3, overrides)
        └── motion/                  # Regressões de banco e integridade com Motion Design
```

---

## Design System e identidade

- **Nome oficial:** **`pauta`**, sempre em minúsculas e sem ponto final.
- **Símbolo:** **Fichas** (duas fichas sobrepostas petróleo `#173134` com aba sálvia `#B6D8CB` sobre `#EFF2E8`), aplicado nos ícones adaptativos (v26/v33), monocromático, legados e splash animado preservando o Motion 1.0.1.
- **Temas:** `Sistema`, `Claro` e `Escuro`, com persistência local imediata via DataStore e adaptação automática dos ícones das barras do sistema.
- **Cores semânticas (19 tokens):**
  - **Claro:** fundo `#EFF2E8`, superfície elevada `#E7EBE0`, texto `#173134` / `#50625C`, destaque pêssego `#F5CCA6`, aula `#DAE8DF`, estudo `#E7E1F3`, avaliação `#F1C3CE`, barra de navegação `#183437` com seleção `#B6D8CB`.
  - **Escuro:** fundo `#14292F`, superfície elevada `#263D41`, texto `#F4F3E9` / `#BBCDC9`, destaque pêssego `#F0C7A8`, aula `#29443F`, estudo `#3C384F`, avaliação `#E6B7C5`, barra de navegação `#294348` com seleção `#A8CDBE`.
  - **Contraste sobre pastéis:** superfícies pastéis (`destaque/pêssego`, `categoria/avaliação`, `navegação/seleção`) usam sempre `#173134` (`texto/sobre-pastel`).
- **Tipografia offline:** `Bricolage Grotesque` (ExtraBold 800) para títulos e números de destaque, e `Manrope` (Regular 400 e Bold 700) para leitura e controles.
- **Motion Design 1.0.1:** transições nativas em Jetpack Compose, centralizadas em `ui/motion/`, com hápticos táteis e respeito integral à preferência de redução de movimento do Android.
- **Acessibilidade e ergonomia:** alvos de toque ≥ `48 dp`, bottom sheets roláveis respeitando insets de teclado e barra de gestos, cabeçalhos fixos protegidos contra sobreposição durante rolagem e rótulos adaptáveis para fontes ampliadas.

---

## Funcionalidades implementadas

### 1. Início
- Estados dedicados para **primeiro acesso** (sem dados fictícios), **dia livre** e **dia com agenda**.
- Destaque para a **próxima aula** (refletindo aulas alteradas, remarcadas ou de reposição, e omitindo aulas canceladas) sem duplicá-la em **Depois, hoje**.
- Seção **Em breve** com as próximas avaliações (provas e trabalhos).
- Acesso às **Preferências** pelo cabeçalho.

### 2. Disciplinas
- **Cadastro manual enxuto:** nome, semestre (`AAAA.P`) e carga horária opcional, com proteção contra duplo clique e duplicidade no mesmo período.
- **Horários recorrentes:** seleção simultânea de múltiplos dias úteis (segunda a sexta) em uma única linha, validação de início/término, prevenção de conflitos e persistência transacional.
- **Detalhe em página única rolável:**
  - **Notas e simulador:** média parcial (com aviso quando estimada por pesos iguais), edição por unidade (`0,0–10,0`, com peso opcional) e **simulador integrado** de médias e reposição que nunca altera as notas reais.
  - **Faltas:** consulta, criação, edição e exclusão de registros com prévia de saldo, alerta quando o limite é excedido e **Desfazer por ID exato**.
  - **Avaliações:** criação, edição (título, tipo, data, horário, unidade, local) e exclusão com confirmação e **Desfazer**.
  - **Horários e docente:** gerenciamento da grade semanal regular e contato via `mailto:`.

### 3. Calendário
- **Três modos no mesmo destino** (`Mês | Semana | Grade`), sem criar abas extras na navegação inferior:
  - **Mês:** grade segunda–domingo com marcadores por categoria.
  - **Semana:** faixa superior deslizante e lista agrupada por dia.
  - **Grade:** visualização semanal compacta das aulas com **intervalos livres (`≥ 15 min`)**, avisos de feriado/suspensão e restauração rápida de aulas canceladas.
- **Filtros compactos** em `Mês` e `Semana`: `Todos`, `Aulas`, `Avaliações`, `Estudos`, `Compromissos` e `Institucional`.
- **Alterações pontuais de aulas:** cancelar só uma ocorrência, alterar horário/local, remarcar data ou cadastrar **aula de reposição** (inclusive sábados e domingos), sem modificar a grade semanal recorrente. Atualiza automaticamente Início, Calendário e detecção de conflitos.
- **Horários de estudo:** cadastro pontual ou recorrente semanalmente (segunda a domingo, com período definido pelo usuário), edição de ocorrência única ou da série inteira e detecção clara de conflitos sem reorganizar automaticamente a agenda.
- **Calendário institucional oficial da UFRN (offline):** dados embarcados para `2027.1` e `2027.2` com referência documental, versão local, seletor de campus e política explícita de marcos: prazos multi-dia de matrícula e solicitações acadêmicas exibem apenas os marcos de **abertura** e **encerramento** (sem poluir dias intermediários), com ficha de detalhe exibindo o intervalo integral; recessos e feriados multi-dia permanecem contínuos.

### 4. Importação local de documentos acadêmicos (SIGAA/UFRN)
- Acesso por **Preferências > Dados > Importar documento** e pelo cartão de primeiro acesso no **Início**.
- Seleção de **PDF pesquisável** via Android SAF (`Histórico acadêmico` ou `Atestado de matrícula`), sem login, sem rede, sem OCR e sem reter o PDF bruto.
- Leitura fora da thread principal, cancelável, com limites defensivos (12 MB / 60 páginas) e tratamento explícito de PDF protegido por senha, escaneado sem texto, vazio, corrompido ou formato não reconhecido.
- **Conferência revisável:** classifica registros em novos, iguais, divergentes e inválidos; padrão conservador não destrutivo (`Manter registro atual`) com escolha individual por divergência e lista expansível por semestre.
- **Gravação atômica:** persiste apenas campos legítimos (atestado não inventa notas; histórico não inventa horários nem notas por unidade), preserva dados manuais e o semestre ativo existente, e salva snapshots oficiais de indicadores (`MC`, `MCN`, `IEA`, `IEAN`) quando detectados.

### 5. Histórico e encerramento de semestre
- **Encerramento de semestre** (acessível por **Disciplinas** ou **Preferências > Dados**): confere situação final (`Aprovada`, `Reprovada`, `Trancada`, `Dispensada`, `Cancelada`) e nota final de cada disciplina com prévia em tempo real da **Média do semestre** e da **MC projetada**, move o período para o Histórico em transação atômica e opcionalmente abre o próximo semestre (`AAAA.P`) como ativo.
- **Reabertura segura:** qualquer semestre concluído pode ser reaberto no detalhe do Histórico sem perda de notas ou registros.
- Seletor de indicadores oficiais (`MC`, `MCN`, `IEA`, `IEAN`).
- Cálculo local da `MC` a partir de semestres concluídos e snapshot oficial quando disponível.
- Detalhe por semestre concluído exibindo a **média das notas do semestre** (distinta da `MC`).
- Indicação transparente de indisponibilidade quando não há dados suficientes ou oficiais.

### 6. Preferências e Backup local
- Aparência (`Sistema` / `Claro` / `Escuro`) e toggle de sugestões de estudo persistidos localmente.
- **Exportar backup:** arquivo JSON versionado (`format = "pauta-backup"`, `schemaVersion = 3`) via SAF, com integridade **SHA-256**.
- **Restaurar backup:** compatibilidade retroativa garantida com backups **v1**, **v2** e **v3**, validação estrita de formato/checksum/referências, preservação do catálogo institucional embarcado, opção de backup de segurança prévio e recuperação automática via `RestoreJournal` + `StartupRecoveryGate`.

---

## Fontes e regras acadêmicas de referência

- **Rendimento, reposição, frequência e indicadores:** `Resolução nº 016/2023-CONSEPE` (UFRN, arts. 108, 113–121, 126 e Anexo II).
  - Notas em `0,0–10,0` (`BigDecimal`), onde vazio (`null`) é distinto de zero (`0,0`).
  - Aprovação direta: média ≥ `6,0` com todas as unidades ≥ `4,0`.
  - Reposição: elegível para média parcial ≥ `3,0`; substitui a menor unidade; exige média final ≥ `5,0` e nota de reposição ≥ `4,0`.
  - Frequência mínima de `75%`, limite inteiro = `piso(25% × carga horária)` ou limite customizado.
- **Calendário institucional 2027 (embarcado localmente em `app/src/main/resources/ufrn/ufrn_calendar_2027.json`):**
  - `Boletim de Serviço UFRN nº 209/2026` (fls. 10–19), `Resolução nº 110/2026-CONSEPE` e `Resolução nº 068/2026-CONSAD`.
  - Versão local `2027.1-2027.2-r1` (`59` eventos oficiais; `2027.1`: `22/02–10/07/2027`; `2027.2`: `02/08–18/12/2027`).

---

## Privacidade e segurança

- **Zero permissões sensíveis:** o `AndroidManifest.xml` não solicita `INTERNET`, `CAMERA`, `POST_NOTIFICATIONS` nem acesso amplo a arquivos.
- **Sem backup automático em nuvem:** `android:allowBackup="false"`.
- **Acesso a arquivos via SAF:** leitura e escrita de backups ocorrem apenas no arquivo explicitamente selecionado pelo usuário.
- **Sem dados pessoais no repositório:** nenhum histórico acadêmico, documento, credencial ou configuração local (`local.properties`, `*.apk`, builds) é versionado.

---

## Como configurar, compilar e testar

### Pré-requisitos
- JDK **17**
- Android SDK com **platform `android-35`** e **build-tools `35.0.0`**

### 1. Configurar `local.properties`
Crie o arquivo `local.properties` na raiz do projeto (ignorado pelo Git):

```properties
sdk.dir=<caminho-do-android-sdk>
```

### 2. Executar testes, lint e builds

**Linux / macOS:**
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

**Windows (PowerShell):**
```powershell
$env:JAVA_HOME = '<caminho-do-jdk-17>'
$env:ANDROID_HOME = '<caminho-do-android-sdk>'
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon
```

Os APKs são gerados em:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release (não assinado): `app/build/outputs/apk/release/app-release-unsigned.apk`

---

## Testes automatizados

A suíte atual contém **54 testes** (unitários JVM e integração Robolectric/Room/DataStore/PDFBox) distribuídos em 19 classes:

- `AcademicRulesTest` (7) — validação de notas, aprovação direta, reposição, faltas, `MC`, indisponibilidade de `MCN` e códigos `AAAA.P`.
- `GradeSimulatorTest` (6) — simulação de notas restantes, pesos diferentes, notas necessárias e reposição sem alterar notas reais.
- `StudyRecurrenceAndConflictTest` (3) — recorrência semanal (inclusive fins de semana), máscara de dias e detecção de conflitos.
- `AgendaResolverTest` (3) — separação entre próxima aula e demais itens, dia livre e grade mensal.
- `CalendarFilterAndTimetableTest` (2) — os 5 filtros de categoria, cálculo de intervalos livres (`≥ 15 min`) e exibição condicional de fins de semana na Grade.
- `InstitutionalBoundaryPolicyTest` (2) — marcos de abertura/encerramento para prazos multi-dia de matrícula, ausência de marcadores intermediários, travessia de mês/ano e recesso contínuo.
- `SigaaUfrnParserTest` (3) — fixtures sintéticas de Histórico e Atestado SIGAA/UFRN, decodificação de horários (`24M12`, `35T34`, `6N12`), indicadores oficiais e rejeição de formatos inválidos.
- `AcademicImportIntegrationTest` (3) — extração real com `pdfbox-android` (válido, protegido por senha, escaneado, vazio, corrompido, `> 12 MB`), divergências com padrão conservador, idempotência, rollback atômico e round-trip de backup v3.
- `PautaFormattersTest` (2) — datas curtas pt-BR sem ponto duplicado, horários e timestamps de backup.
- `PautaPersistenceIntegrationTest` (2) — cadastro, notas, faltas com Desfazer exato e preferências.
- `AbsenceAndAssessmentEditTest` (2) — edição e exclusão de faltas e avaliações com confirmação e restauração.
- `ClassScheduleMultiDayTest` (2) — cadastro transacional de aulas regulares em múltiplos dias úteis e prevenção de duplicidades.
- `ClassSessionOverrideTest` (1) — cancelamento, alteração, remarcação, reposição em fim de semana, preservação da grade semanal e conflitos.
- `DatabaseMigrationAndBackupCompatTest` (2) — migração SQLite `v1 → v3` (`MIGRATION_1_2` + `MIGRATION_2_3`), restauração de backups legados `v1`/`v2` e round-trip `v3`.
- `PautaBackupIntegrationTest` (2) — exportação/restauração com backup de segurança e rejeição de arquivo adulterado.
- `InstitutionalCalendarTest` (2) — carregamento offline do catálogo UFRN 2027, filtro por campus e preservação em restaurações.
- `PautaMotionMathTest` (7) — curvas, molas e equações do Motion Design.
- `PautaMotionRegressionTest` (1) — versão atual do banco (`v3`) e integridade de ações com Desfazer.
- `PautaPerformanceBenchmarkTest` (2) — regressões de custo das operações de agenda e grade mensal.

---

## Próximas etapas (roadmap aprovado)

- Organização inteligente dos estudos.
- Widgets Android autorais, visualmente compatíveis com miolo e canto.
- Atalhos rápidos no ícone do aplicativo.
- Lembretes locais opcionais.
- Exportação de calendário em formato ICS.
- Auditoria e estabilização final.

---

## Licenças de terceiros

As fontes embarcadas localmente seguem a **SIL Open Font License 1.1** e seus textos completos acompanham o projeto em:
- `app/src/main/assets/licenses/OFL-Bricolage-Grotesque.txt`
- `app/src/main/assets/licenses/OFL-Manrope.txt`
