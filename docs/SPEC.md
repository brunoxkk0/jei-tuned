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
| G6 | Entrar no mundo sem esperar o índice de tooltips | Índice `$` construído em fatias por quadro; leitura antes do fim conclui na hora |
| G7 | Menos resolução repetida de displays no registro de receitas | Tags e displays compostos vanilla resolvidos uma vez por registro; verificação sem divergências |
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

### 4.4 Índice de tooltips adiado (G6) — mixin

Origem: perfil JFR. ~90 % de "Building ingredient filter" (~5–6 s) é o JEI gerando o tooltip de cada
ingrediente para o índice `$` (atributos do NeoForge, Artifacts, Apotheosis…). É código de outros mods;
o que dá para mudar sem alterar resultado é **quando** isso roda.

- `ElementSearchMixin`: em `ElementSearch.createSearchable`, para o prefixo `$` com modo diferente de
  `DISABLED`, devolve um `PrefixedSearchable` sobre `DeferredSearchStorage` (storage vazia + fila de infos).
- `TooltipIndexer`: em `RenderFrameEvent.Post`, indexa por até 4 ms do quadro na thread de render.
  Não roda com Shift/Ctrl/Alt pressionados (mods mostram linhas extras de tooltip nesse caso).
- Leituras (`getSearchResults`, `getAllElements`, `statistics`) concluem a fila na hora: quem busca antes do
  fim espera o mesmo que esperaria no início, e vê o mesmo índice.
- Escritas não forçam a fila: `put` vai direto (resultados são conjuntos); `removeAll` também tira os
  valores da fila. Para storages desconhecidas, `removeAll` conclui a fila antes (o retorno pode depender
  do conteúdo).
- Diferença conhecida: o tooltip é gerado alguns segundos depois do início. Um tooltip que dependa de estado
  que mude nesse intervalo (ex.: equipamento do jogador) é indexado com o estado novo.

### 4.5 Cache de resolução de `SlotDisplay` (G7) — mixin

Origem: perfil JFR. O JEI resolve cada `SlotDisplay` de cada receita do zero (para cada tipo de ingrediente),
e as mesmas tags (`#planks`, `#ingots/iron`…) aparecem em milhares de receitas.

- `PluginLoaderMixin` abre o cache no início de `createRecipeManager` e fecha no fim (`finally`); fora disso,
  inclusive ao abrir receitas na GUI, nada é cacheado.
- `SlotDisplayIngredientResolverMixin` envolve os dois `resolve`; a chave é (identidade do `ContextMap`,
  papel, tipo de ingrediente ou todos, display por valor).
- Só entram displays vanilla cuja resolução depende só do valor e que expandem para várias entradas:
  `TagSlotDisplay`, `Composite`, `WithRemainder`, `OnlyWithComponent`, `WithAnyPotion`, `AnyFuel` (com filhos
  também puros). Ficam de fora: item único (resolver custa o mesmo que consultar), `SmithingTrimDemoSlotDisplay`
  e `DyedSlotDemo` (sorteiam com semente na identidade do objeto) e displays de mods.
- O resultado (`SlotIngredient`, `SlotDisplayData`) é imutável, então compartilhar entre receitas é seguro.
- `debug.verifySlotDisplayCache = true` resolve de novo cada acerto e compara UIDs e metadados; no pack de
  teste: ~1 milhão de acertos verificados, 0 divergências.
- Tentado e descartado: cache de UID por identidade do ingrediente (25 % de acerto, sem ganho medido).

## 5. Configuração (`config/jeituned-client.toml`)

| Chave | Padrão | Efeito |
|-------|--------|--------|
| `search.gramIndex` | `true` | Usa `GramSearchStorage`; `false` mantém o Lucene do JEI |
| `brewing.index` | `true` | Usa o índice de poções; `false` executa o código original |
| `anvil.skipFakeMenuSync` | `true` | Não sincroniza slots da bigorna falsa do JEI |
| `tooltips.deferIndex` | `true` | Constrói o índice `$` depois de entrar no mundo, em fatias por quadro |
| `recipes.slotDisplayCache` | `true` | Resolve cada tag/display composto repetido uma vez durante o registro de receitas |
| `debug.verifySlotDisplayCache` | `false` | Recalcula cada acerto do cache e loga divergências (lento; para relatórios de bug) |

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
4. **Índice adiado** (JUnit): fila parcialmente processada × construção imediata, com `GramSearchStorage` e
   com o `LuceneSearchStorage` do JEI; remoção e reinserção sobre fila parcial; mixin aplicado.
5. **Cache de displays** (JUnit + jogo): classificação de displays puros/impuros, transparência do cache,
   mixins aplicados; no pack, rodada com `debug.verifySlotDisplayCache` sem divergências.
6. **Build** do jar e carga na instância de teste com JEI 29.54.0.123: log sem erro de mixin,
   busca por `@mod`, `#tag`, `$tooltip` e texto livre funcionando.

## 8. Estrutura

```
jei-tuned/
  README.md  CHANGELOG.md  CONTRIBUTING.md  SECURITY.md  LICENSE
  docs/SPEC.md
  .github/                        CI, release, templates
  build.gradle  settings.gradle  gradle.properties  gradlew*
  src/main/java/dev/jeituned/
    JeiTuned.java                  entrada + config
    JeiTunedConfig.java
    JeiTunedPlugin.java            @JeiPlugin → registerAdvancedSearch
    search/GramSearchStorage.java
    search/GramSearchStorageFactory.java
    brewing/BrewingRecipeIndex.java
    anvil/OffscreenMenu.java
    tooltip/DeferredSearchStorage.java
    tooltip/TooltipIndexer.java
    display/SlotDisplayCache.java
    mixin/BrewingRecipeMakerMixin.java
    mixin/AnvilHelperMixin.java
    mixin/AbstractContainerMenuMixin.java
    mixin/ElementSearchMixin.java
    mixin/PluginLoaderMixin.java
    mixin/SlotDisplayIngredientResolverMixin.java
  src/main/resources/
    META-INF/neoforge.mods.toml
    jeituned.mixins.json
  src/test/java/dev/jeituned/...
```
