# JEI Tuned — Especificação

Mod open source (MIT) para NeoForge 26.1.2 que acelera o JEI 29.54.x sem GPU,
sem bibliotecas nativas, sem rede e sem código de terceiros fechado.

## 1. Objetivos

| # | Objetivo | Medida de sucesso |
|---|----------|-------------------|
| G1 | Busca de ingredientes mais rápida que o Lucene padrão do JEI | Consulta de 3+ caracteres não varre todos os termos; teste de equivalência 100% |
| G2 | Inicialização do JEI mais rápida com muitas poções | Deduplicação de receitas de poção O(1) por candidata em vez de O(n) |
| G3 | Resultado idêntico ao JEI | Mesmos ingredientes para qualquer token; mesmas receitas de poção |
| G5 | Menos tempo nas receitas de bigorna do JEI | Bigorna falsa sem sincronização de slots; resultados idênticos |
| G4 | Falha segura | Qualquer recurso pode ser desligado na config; mixin ausente não derruba o jogo |

## 2. Fora de escopo (decisões deliberadas)

- **Start assíncrono do JEI**: mexe em estado do jogo fora da thread do cliente; risco alto, ganho dependente do pack.
- **Cache de resultados de busca**: o índice novo já responde em microssegundos; cache só traria invalidação a mais.
- **`distinct()` de receitas e conjunto de receitas ocultas**: o JEI já usa `HashSet`/`IdentityHashMap`; não há ganho mensurável.
- GPU, OpenCL, Vulkan, JNI, servidores de rede, telemetria: proibidos.

## 3. Regras de proveniência (clean room)

- A única fonte de código consultada é o JEI (MIT), via `-sources.jar` oficial.
- Nenhum código, nome interno ou estrutura do JEI Rewired/Quantified API (fechados) é usado.
  A análise deles serviu só para identificar *quais* caminhos do JEI são lentos.

## 4. Componentes

### 4.1 `GramSearchStorage` (G1) — via API pública do JEI

Registrado em `IModPlugin.registerAdvancedSearch` com
`IAdvancedSearchRegistration.replaceSearchStorage(ISearchStorageBuilderFactory)`. Sem mixin.

**Contrato a preservar** (o de `LuceneSearchStorage` do JEI):
- `getSearchResults(token)` devolve todo valor que tenha ao menos uma chave em que
  `key.contains(token)` — substring literal, sensível a maiúsculas.
- `getAllElements` devolve todos os valores vivos.
- `removeAll` remove por identidade (`==`) e sempre retorna `true`.
- `put` depois do `build()` precisa funcionar (ingredientes adicionados em runtime).

**Estrutura:**
- Chaves deduplicadas: `String -> keyId`; cada chave guarda a lista de `valueId`.
- Valores: tabela `valueId -> T` com mapa de identidade `T -> valueId`; remoção = tombstone (null).
- Índice invertido de **trigramas** (3 chars → `long`) e **bigramas** (2 chars → `int`) sobre chaves.
  Listas de postings crescem em ordem de `keyId` (sem duplicatas por chave).
- Consulta:
  - token ≥ 3: pega a lista do trigrama mais raro do token; se algum trigrama não existe → vazio;
    verifica `key.contains(token)` em cada candidato.
  - token = 2: lista do bigrama, depois verificação.
  - token = 1: varredura de todas as chaves (mesmo custo do Lucene, caso raro).
- Compactação: quando tombstones > valores vivos, listas de valores são reescritas sem os mortos.
- Thread: mesma garantia do JEI (acesso da thread de busca do JEI); sem sincronização extra.

### 4.2 Índice de receitas de poção (G2) — mixin

Alvo: `mezz.jei.library.util.BrewingRecipeMakerCommon#getNewPotions`.
O JEI faz `recipes.stream().filter(recipe::equals).findFirst()` para cada par (poção, reagente).

- `@WrapOperation` (MixinExtras, já incluso no NeoForge) em `Collection.stream()`, capturando o
  local `recipe` com `@Local`; devolve `Stream.of(existente)` ou `Stream.empty()` a partir de um
  `HashMap<recipe, recipe>` associado à coleção.
- `@WrapOperation` em `Collection.add` / `Collection.remove` do mesmo método mantém o índice.
- O índice é reconstruído a partir da coleção se o tamanho divergir (defesa contra mutação externa).
- Equivalência: `HashMap.get` usa `hashCode/equals`; `JeiBrewingRecipe` define ambos pelo `uid`.
- Mixin com `require = 0`: se o JEI mudar o método, o mixin é ignorado com aviso no log.
- Fica na seção comum (`mixins`) do `jeituned.mixins.json`: a classe só é carregada pelo JEI no cliente,
  e assim o teste sob FML (que roda como servidor) consegue provar que os handlers são aplicados.

### 4.3 Bigorna falsa sem sincronização (G5) — mixin

Origem: perfil JFR da entrada no mundo (modpack de ~300 mods): ~42 % do registro de receitas do JEI está em
`AnvilRecipeMaker`, e ~28 % em `AbstractContainerMenu.broadcastChanges()`.

O JEI calcula os resultados de encantamento colocando itens numa `AnvilMenu` falsa
(`AnvilHelper.getFakeAnvilMenu`). Cada `Slot.set` chama `slotsChanged` → `broadcastChanges()`, que percorre
todos os slots (inclusive o inventário do jogador) e copia cada item para o estado "último enviado".
Esse estado só serve para sincronizar listeners e o cliente remoto, e o menu falso não tem nenhum dos dois.

- `AnvilHelperMixin`: no retorno de `getFakeAnvilMenu`, marca o menu como *offscreen* (se a config permitir).
- `AbstractContainerMenuMixin`: no início de `broadcastChanges`, cancela **somente** se o menu está marcado,
  `synchronizer == null` e não há `containerListeners`. Se algum dia ganhar um observador, volta a sincronizar.
- O resultado (`slot de saída`, `getCost()`) vem de `createResult()`, que não lê o estado sincronizado.

## 5. Configuração (`config/jeituned-client.toml`)

| Chave | Padrão | Efeito |
|-------|--------|--------|
| `search.gramIndex` | `true` | Usa `GramSearchStorage`; `false` mantém o Lucene do JEI |
| `brewing.index` | `true` | Usa o índice de poções; `false` executa o código original |
| `anvil.skipFakeMenuSync` | `true` | Não sincroniza slots da bigorna falsa do JEI |

Mudanças exigem reiniciar o jogo (o JEI lê a storage só ao iniciar).
Estatísticas do índice saem pelo `statistics()` que o próprio JEI já loga em modo debug.

## 6. Dependências

- NeoForge 26.1.2.130, Java 25, ModDevGradle 2.0.149.
- JEI `29.54.0.x` (dependência obrigatória, faixa `[29.54,30)` no `neoforge.mods.toml`).
- Nada mais em runtime. Testes: JUnit 5.

## 7. Verificação

1. **Teste de equivalência** (JUnit): milhares de chaves aleatórias, tokens de 1–6
   caracteres, comparação com o `LuceneSearchStorage` real do JEI; inclui `put` após `build`, `removeAll`,
   reinserção do mesmo valor, chaves repetidas e Unicode.
2. **Teste do índice de poções** (JUnit): sequência de add/remove/consulta comparada com varredura linear;
   teste sob FML que carrega `BrewingRecipeMakerCommon` e confirma os 4 handlers aplicados.
3. **Bigorna** (JUnit sob servidor de teste do NeoForge): `AnvilMenu` real marcada e não marcada,
   todo item encantável × todo encantamento × todo nível, mesmo item resultante, componentes e custo;
   menu sintético confirma que com listener a sincronização volta a rodar.
4. **Build** do jar e carga na instância de teste com JEI 29.54.0.123: log sem erro de mixin,
   busca por `@mod`, `#tag`, `$tooltip` e texto livre funcionando.

## 8. Estrutura

```
jei-tuned/
  SPEC.md  README.md  LICENSE
  build.gradle  settings.gradle  gradle.properties  gradlew*
  src/main/java/dev/jeituned/
    JeiTuned.java                  entrada + config
    JeiTunedConfig.java
    JeiTunedPlugin.java            @JeiPlugin → registerAdvancedSearch
    search/GramSearchStorage.java
    search/GramSearchStorageFactory.java
    brewing/BrewingRecipeIndex.java
    anvil/OffscreenMenu.java
    mixin/BrewingRecipeMakerMixin.java
    mixin/AnvilHelperMixin.java
    mixin/AbstractContainerMenuMixin.java
  src/main/resources/
    META-INF/neoforge.mods.toml
    jeituned.mixins.json
  src/test/java/dev/jeituned/...
```
