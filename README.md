# pauta. 2.0

Aplicativo Android nativo para organização acadêmica pessoal — **offline-first**, sem login, sem servidor próprio e sem integração/scraping com portais institucionais.

> **Status:** `v2.0.0` (`versionCode 1`) — fases **F0** (fundação independente), **F1** (design system, navegação e fluxo vertical) e base de **F2/Backup** (calendário, histórico e backup/restauração local) concluídas. Motion Design autoral não integra esta fase.

---

## Princípios de produto

- **Foco e simplicidade:** quatro destinos principais (`Início`, `Disciplinas`, `Calendário`, `Histórico`), sem abas extras de utilidade nem dashboards ornamentais.
- **100% local e offline:** todos os dados ficam apenas no dispositivo. O app não substitui o sistema oficial da universidade; atua como complemento pessoal de consulta rápida.
- **Precisão e honestidade de dados:** cálculos com `BigDecimal` na camada de domínio; ausência de dado (`null`) é distinta de `0,0`; indicadores dependentes de dados populacionais não são inventados.
- **Controle e recuperação:** ações destrutivas exigem confirmação, registros de falta suportam **Desfazer por ID exato**, e restaurações de backup utilizam prévia, snapshot prévio opcional e journal de recuperação.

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
| Room (schema exportado v1) | `2.6.1` |
| DataStore (Preferences) | `1.1.1` |
| Coroutines | `1.9.0` |
| Testes (JUnit / Robolectric / Test Core) | `4.13.2` / `4.14.1` / `1.6.1` |

---

## Estrutura do projeto

```text
app/
├── schemas/                         # Esquemas Room exportados (v1)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml      # Sem permissões INTERNET/CAMERA/NOTIFICATIONS
    │   ├── assets/licenses/         # Licenças OFL das fontes locais
    │   ├── res/
    │   │   ├── drawable/            # Ícones vetoriais e ícone adaptativo
    │   │   ├── font/                # Bricolage Grotesque e Manrope (variáveis, offline)
    │   │   ├── mipmap-anydpi-v26/   # Launcher adaptativo e monocromático
    │   │   ├── values/              # Tema claro, cores e strings
    │   │   └── values-night/        # Tema escuro
    │   └── java/app/pauta/
    │       ├── PautaApplication.kt  # Startup e fast-path de recuperação
    │       ├── MainActivity.kt      # Edge-to-edge e SplashScreen API
    │       ├── di/                  # AppContainer (injeção manual)
    │       ├── domain/              # Kotlin puro (sem imports Android)
    │       │   ├── backup/          # Formato JSON versionado, SHA-256 e validação
    │       │   ├── error/           # Erros tipados de domínio
    │       │   ├── model/           # Entidades e estruturas derivadas
    │       │   ├── repository/      # Contratos de repositório e transação
    │       │   ├── rules/           # Regras acadêmicas e resolvedor de agenda
    │       │   ├── service/         # Casos de uso transacionais
    │       │   └── time/            # TimeProvider injetável
    │       ├── data/                # Implementações locais
    │       │   ├── backup/          # BackupService (SAF), RestoreJournal e RecoveryGate
    │       │   ├── local/           # PautaDatabase, DAOs, entidades, converters e mappers
    │       │   ├── preferences/     # DataStorePreferencesRepository
    │       │   └── repository/      # RoomPautaRepository e RoomTransactionRunner
    │       └── ui/                  # Jetpack Compose + MVVM
    │           ├── PautaApp.kt      # NavHost e barra inferior flutuante
    │           ├── AppViewModelProvider.kt
    │           ├── theme/           # 19 tokens semânticos, tipografia e temas
    │           ├── common/          # Formatadores pt-BR
    │           ├── components/      # Barra inferior, botões, campos, headers, sheets
    │           ├── home/            # Início
    │           ├── courses/         # Disciplinas, cadastro manual e detalhe
    │           ├── calendar/        # Calendário (mês/semana) e compromissos
    │           ├── history/         # Histórico, indicadores e detalhe de semestre
    │           └── preferences/     # Preferências e backup/restauração local
    └── test/java/app/pauta/
        ├── domain/                  # Testes unitários de regras e agenda
        └── data/                    # Testes de integração (Robolectric + Room + Backup)
```

---

## Design System

- **Temas:** `Sistema`, `Claro` e `Escuro`, com persistência local imediata via DataStore.
- **Cores semânticas (19 tokens):**
  - **Claro:** fundo `#EFF2E8`, superfície elevada `#E7EBE0`, texto `#173134` / `#50625C`, destaque pêssego `#F5CCA6`, aula `#DAE8DF`, estudo `#E7E1F3`, avaliação `#F1C3CE`, barra de navegação `#183437` com seleção `#B6D8CB`.
  - **Escuro:** fundo `#14292F`, superfície elevada `#263D41`, texto `#F4F3E9` / `#BBCDC9`, destaque pêssego `#F0C7A8`, aula `#29443F`, estudo `#3C384F`, avaliação `#E6B7C5`, barra de navegação `#294348` com seleção `#A8CDBE`.
  - **Contraste sobre pastéis:** em ambos os temas, superfícies pastéis (`destaque/pêssego`, `categoria/avaliação`, `navegação/seleção`) usam sempre `#173134` (`texto/sobre-pastel`).
- **Tipografia offline:** `Bricolage Grotesque` (ExtraBold 800, `wdth=100`, `opsz=14`) para títulos e números de destaque, e `Manrope` (Regular 400 e Bold 700) para leitura e controles.
- **Acessibilidade base:** alvos de toque ≥ `48 dp`, campos ≥ `72 dp`, ações principais ≥ `56 dp`, cabeçalhos semânticos, mensagens de erro inline junto aos campos e empilhamento automático (*reflow*) em cartões de disciplina quando a fonte do sistema está ampliada.

---

## Funcionalidades implementadas

### 1. Início
- Estados dedicados para **primeiro acesso** (sem dados fictícios), **dia livre** e **dia com agenda**.
- Destaque para a **próxima aula** do dia sem duplicá-la na seção **Depois, hoje**.
- Seção **Em breve** com as próximas avaliações (provas e trabalhos).
- Acesso às **Preferências** pelo ícone no cabeçalho.

### 2. Disciplinas
- **Cadastro manual enxuto:** nome, semestre (`AAAA.P`) e carga horária opcional. Proteção contra duplo clique e duplicidade no mesmo período.
- **Lista do semestre ativo:** média parcial (`—` quando sem notas) e saldo de faltas restantes (`Não informado` se não houver carga ou limite).
- **Detalhe em página única rolável:**
  - **Notas:** média parcial com aviso quando estimada por pesos iguais, edição por unidade (`0,0–10,0`, aceitando vírgula ou ponto, erro inline para inválidos) e opção explícita de remover nota (`null` ≠ `0,0`).
  - **Faltas:** registro por horas-aula com seletor de data, stepper `−`/`+`, prévia do saldo antes de salvar, alerta textual quando o limite é excedido (sem ocultar registros) e **Snackbar com Desfazer por ID exato**.
  - **Avaliações:** criação e remoção de provas/trabalhos vinculados à disciplina (refletidos em Início e Calendário sem duplicação).
  - **Horários e docente:** gerenciamento de horários semanais por dia/sala e contato do docente via intent `mailto:`.

### 3. Calendário
- Alternância única entre **Mês** e **Semana** (segunda a domingo), preservando a data selecionada.
- Navegação de período separada do seletor, células de `48 dp` e marcadores visuais por categoria.
- Criação de novos compromissos (prova, estudo ou compromisso acadêmico), com suporte a **dia inteiro** sem deslocamento indevido de fuso.

### 4. Histórico
- Seletor de indicadores oficiais (`MC`, `MCN`, `IEA`, `IEAN`).
- Cálculo local da `MC` a partir de semestres concluídos e snapshot oficial quando disponível.
- Detalhe por semestre concluído exibindo a **média das notas do semestre** (distinta da `MC`).
- Indicação transparente de indisponibilidade quando não há dados suficientes ou oficiais.

### 5. Preferências e Backup local
- Aparência (`Sistema` / `Claro` / `Escuro`) e toggle de sugestões de estudo persistidos localmente.
- **Exportar backup:** arquivo JSON versionado (`format = "pauta-backup"`, `schemaVersion = 1`) salvo via Storage Access Framework (SAF), com verificação de integridade **SHA-256** e atualização de data somente após confirmação.
- **Restaurar backup:** prévia (arquivo, data, contagens), validação estrita de formato/versão/checksum/referências, opção padrão de criar **backup de segurança dos dados atuais** antes de substituir e recuperação automática via `RestoreJournal` + `StartupRecoveryGate` em caso de falha ou interrupção.

---

## Regras acadêmicas de referência

Implementadas na camada de domínio (`app/src/main/java/app/pauta/domain/rules/AcademicRules.kt`) com base na **Resolução UFRN nº 016/2023-CONSEPE** (arts. 108, 113–121, 126 e Anexo II):

- **Notas:** intervalo inclusivo `0,0–10,0` com até uma casa decimal (`BigDecimal`). Vazio significa ausência (`null`), nunca zero.
- **Aprovação direta (rendimento):** média ≥ `6,0` com todas as unidades ≥ `4,0`.
- **Reposição:** elegibilidade para média parcial ≥ `3,0`; substitui apenas a menor unidade; aprovação exige resultado final ≥ `5,0` e nota de reposição ≥ `4,0`.
- **Frequência:** mínimo de `75%`. Limite inteiro = `piso(25% × carga horária)` (ex.: `60h → 15`, `59h → 14`) ou limite customizado informado pelo usuário.
- **Indicadores acumulados:**
  - `MC`: média ponderada pela carga horária dos componentes concluídos com êxito (`APPROVED`), nota numérica e carga horária `> 0`; exclui trancados, cancelados, reprovados e dispensados.
  - `MCN`, `IEA` e `IEAN`: marcados como indisponíveis localmente na ausência de snapshot oficial (não há estimativa sem dados populacionais ou fatores oficiais).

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

No Windows, escape barras invertidas e dois-pontos (exemplo: `sdk.dir=C\:\\Android\\Sdk`).

### 2. Executar testes e gerar o APK de debug

**Linux / macOS:**
```bash
./gradlew testDebugUnitTest assembleDebug
```

**Windows (PowerShell):**
```powershell
$env:JAVA_HOME = '<caminho-do-jdk-17>'
$env:ANDROID_HOME = '<caminho-do-android-sdk>'
.\gradlew.bat testDebugUnitTest assembleDebug
```

O APK de debug é gerado em:
```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Testes automatizados

A suíte atual contém **14 testes** (unitários JVM + integração Robolectric/Room/DataStore):

- **`AcademicRulesTest` (7):** validação de notas (vírgula, zero, ausência, inválidos), critérios de aprovação direta e reposição, cálculo de limite/saldo/excesso de faltas, `MC` ponderada, indisponibilidade de `MCN` e códigos de período `AAAA.P`.
- **`AgendaResolverTest` (3):** separação entre próxima aula e demais itens do dia sem duplicação, estado de dia livre com próxima avaliação e grade mensal segunda–domingo preservando eventos de dia inteiro.
- **`PautaPersistenceIntegrationTest` (2):** cadastro sem carga horária, edição/limpeza de notas, desfazer falta por ID exato, reoferta independente em outro semestre e persistência do tema no DataStore.
- **`PautaBackupIntegrationTest` (2):** exportação e restauração com backup de segurança preservado, além de rejeição de arquivos de outro app ou com checksum SHA-256 adulterado sem alterar dados locais.

---

## Próximas fases (roadmap)

- **F2:** simulador interativo de média e reposição na tela de detalhe; edição de faltas e avaliações; estudos recorrentes semanais com detecção de conflitos; catálogo estático datado do calendário institucional.
- **F3:** motor determinístico local de sugestões de estudo (contextual e dispensável).
- **F4:** importação local de PDFs acadêmicos com leitura cancelável, tela de conferência de divergências e transação idempotente.
- **F5:** validação visual claro/escuro em dispositivo físico, TalkBack, escala máxima de fonte do sistema, modo avião e build release.

---

## Licenças de terceiros

As fontes embarcadas localmente seguem a **SIL Open Font License 1.1** e seus textos completos acompanham o projeto em:
- `app/src/main/assets/licenses/OFL-Bricolage-Grotesque.txt`
- `app/src/main/assets/licenses/OFL-Manrope.txt`
