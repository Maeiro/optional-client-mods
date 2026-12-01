# Optional Client Mods

Carregador experimental de mods opcionais de cliente para Project Zomboid. Versão atual: **0.4.0**, para **PZ 42.22.2**.

Carregador experimental para Project Zomboid 42.22.2 e ZombieBuddy. Por padrão, `mode=active` inspeciona automaticamente os mods habilitados no menu de cada jogador; cada pessoa pode ter sua seleção. Não existe uma lista fixa de mods nem é preciso cadastrar cada ID no carregador. O arquivo `Zomboid/Lua/OptionalClientMods.properties` permite adicionar IDs extras em `mods=` ou excluir IDs em `exclude=`. Para manter a interface vanilla, use `mode=manual` com `mods=` vazio.

A classificação é estrutural e conservadora: reconhece os formatos suportados, rejeita conteúdo de mundo/servidor e marca como inconclusivos os pacotes que exigem suporte adicional. A pasta client não prova que um script é puramente visual. Scripts de OptionScreens e alterações reconhecidas no estado do menu ou no fluxo de conexão tornam o pacote inconclusivo para restauração tardia. Comentários, strings, consultas de visibilidade e um evento OnMainMenuEnter de atualização visual não bastam para recusar um pacote. Essa triagem é conservadora, não uma análise completa do comportamento de Lua. O resultado por mod fica em `Zomboid/Lua/OptionalClientMods-status.txt`, gerado a cada conexão com o carregador ativo. DISPATCHED significa que os scripts foram encaminhados ao motor Lua, não que todas as funções do mod foram validadas. Um mod recusado não cancela os outros. Dependências opcionais precisam estar selecionadas e vir primeiro na ordem do menu.

Não há lista fixa de mods. O protótipo suporta pacotes com Lua em `media/lua/client`, imagens PNG em `media/ui` e `media/textures` e traduções JSON da linguagem atual com fallback inglês, combinando `common` e a pasta de versão selecionada pelo jogo. Traduções existentes são preservadas. Fontes PSD, TXT de tradução antigos e TXT inertes em AnimSets/actiongroups não são executados. Bloqueia com motivo no console pacotes contendo outros recursos, dependências ausentes ou arquivos que substituem recursos já montados. Um mod anunciado como client-side pode conter shared Lua, fontes, Java ou packs: esses formatos ainda precisam de suporte específico. Isso não é um sandbox: Lua em client também pode enviar comandos ou alterar gameplay. Instale apenas mods que você confia e que o administrador permite.

## Cliente

1. Execute `install-client.ps1` (ou copie `Contents/mods/OptionalClientMods` para a pasta `mods` do cache real do jogador).
2. Instale ZombieBuddy com seu agente e habilite `ZombieBuddy` e `OptionalClientMods` no menu Mods. Aprove o JAR experimental quando solicitado. Reinicie o jogo por completo.
3. Instale os mods desejados via Workshop e habilite-os no menu. O modo automático usa essa seleção ao conectar. Alternativamente, `mode=manual` usa apenas os IDs definidos em `mods=`.
4. Entre em um servidor que tenha o mod de permissão abaixo. Veja as linhas `[OptionalClientMods]` e eventuais erros Lua em `console.txt`.

## Servidor

Copie `Contents/mods/OptionalClientModsPolicy` para a pasta `mods` do cache real do servidor. Com o servidor desligado, acrescente `OptionalClientModsPolicy_v1` à linha `Mods=` do perfil, preservando o restante. Distribua também essa pequena pasta aos jogadores (mod local não é baixado automaticamente). Para distribuição pública pelo Workshop, ainda é necessário publicar o pacote de permissão; nada foi publicado por este projeto.

Todos carregam apenas o marcador vazio de permissão; cada jogador decide instalar o carregador e escolher suas interfaces. O agente ZombieBuddy não é necessário no servidor para esse marcador. O carregador ignora servidores sem esse ID. O marcador anuncia consentimento, não é um controle anti-cheat.

## Funcionamento e limites

Um hook Java após `LuaManager.LoadDirBase()` monta apenas os recursos opcionais e executa seus scripts antes de `OnGameBoot`. Mantém a lista de mods do servidor e a rotina normal de checksum. Os scripts opcionais são executados fora da enumeração usada para calcular esse checksum: por isso manter `DoLuaChecksum=true` não verifica esses scripts adicionais. Isso é uma exceção deliberada, não uma garantia de integridade do cliente.

Cada pacote é validado por inteiro antes de ser aceito; os pacotes rejeitados são relatados individualmente. Imagens de interface podem substituir imagens vanilla; colisões com recursos de outros mods continuam bloqueadas. Traduções são lidas diretamente, sem substituir os arquivos de tradução vanilla. Os caminhos dos scripts preservam a grafia original; scripts presentes no cache Lua são ignorados também quando o caminho difere apenas em maiúsculas. Uma pasta common ausente é opcional. Repetições no mesmo ambiente Lua são ignoradas; uma nova conexão com novo ambiente carrega novamente. Mods já fornecidos pelo servidor seguem o carregamento normal. Erros de execução Lua são registrados pelo jogo; não existe rollback de código Lua já executado. Alguns mods esperam constar em `getActivatedMods()` ou ser carregados antes dos scripts vanilla; esses casos precisam de adaptação. Não há promessa de compatibilidade universal.

Para remover, desative `OptionalClientMods` no menu e reinicie o jogo. O script de instalação não altera o executável, saves, configuração de inicialização Java nem listas de mods do servidor.

## Compilação e validação

`./build.ps1` compila com JDK 17+ contra a API do ZombieBuddy instalado, sem redistribuir bibliotecas do jogo ou do framework. `./test.ps1` verifica planejamento de recursos, opt-in, ordem e rejeição de conteúdo compartilhado com arquivos de teste. Também exercita o carregador com APIs simuladas do jogo, usando os arquivos instalados do CleanHotBar: versão completa, substituição de ícones vanilla, carregamento único e reconexão. A conexão real e o comportamento visual ainda precisam ser exercitados no jogo; os testes automatizados não substituem isso.


## Revisão dos seis exemplos (0.3.0)

- Obvious Skill Tapes: o evento de menu atualiza a prévia da cor. Passa pela inspeção; não substitui o menu.
- TheShortcut: a consulta MainScreen.instance:isVisible() apenas esconde atalhos no menu de pausa. Os dois scripts shared de compatibilidade do construtor de crafting/marcador foram revisados.
- BetterSortCC: os scripts shared revisados atualizam DisplayCategory e categorias de fluidos. Os wrappers de ações preservam a execução original e atualizam a apresentação.
- Neat_Crafting instalado: NC_ReturnPlacedItemAction declara uma nova classe de ação que o servidor precisa reconstruir. A recusa permanece.
- Neat_Building instalado: a própria metadata identifica a variante full legacy, com receitas, entidades, pack e tiledef. Existe Neat_Building_UIOnly no mesmo Workshop, mas o carregador ainda não suporta o pack gráfico dessa variante. Não houve troca automática de variantes.
- RealisticDash instalado: RadioSourceSync.lua atende SetRadioSource e retransmite a seleção rádio/CD aos jogadores. A parte visual poderia ter modo local limitado, mas esse modo não foi implementado nem o recurso de sincronização declarado funcional sem servidor.

O recurso resources/reviewed-shared.properties guarda as impressões SHA-256 dos scripts shared revisados (Better Sorting e TheShortcut). Um shared desconhecido continua inconclusivo. Atualizações que mudem seu conteúdo exigem revisão; o build não regenera permissões automaticamente. Shared aprovado é carregado antes de client, seguindo as pastas de procura require já configuradas pelo jogo. Não é sandbox ou certificação de segurança.

Os testes de 0.3.0 cobrem os seis pacotes instalados, preservam a rejeição do Mod Load Order Sorter e ChuckleberryFinn Alert System, e verificam que uma alteração no shared revisado o bloqueia novamente. Não substituem uma conexão real.


## Análise de código (0.4.0)

O carregador agora usa o parser LuaJ 3.0.1 para produzir uma árvore sintática, sem executar o código durante a inspeção. NameResolver distingue variáveis locais de globais. A análise acompanha aliases locais estáveis, definições de funções, callbacks, algumas mutações indiretas e chamadas protegidas com pcall/xpcall. Declarações e corpos de funções são inspecionados inclusive quando a execução é adiada; não há prova completa de alcance ou fluxo de controle.

PackageAnalysis monta as dependências require literais entre os módulos client/shared do pacote e identifica referências disponíveis no mapa de arquivos do jogo. Todos os módulos elegíveis são analisados: um efeito de servidor numa dependência também impede aceitar o pacote. Imports externos não disponíveis ficam identificados como UNRESOLVED; não existe inferência completa dos exports de módulos externos.

As classes registradas são LOCAL_DATA_OR_UI_CANDIDATE, CLIENT_CANDIDATE com efeitos desconhecidos, SERVER_DEPENDENCY, MENU_LIFECYCLE e INCONCLUSIVE_DYNAMIC. Um candidato não é certificação de segurança nem confirmação de funcionamento. Clientes seguem a política de compatibilidade existente para chamadas de efeito desconhecido, registrando a incerteza. Shared novo só é aceito automaticamente quando suas operações e imports passam pelos critérios conservadores; as exceções antigas por hash continuam para shared revisado com efeitos ainda não inferidos. Elas não anulam evidências explícitas de menu, servidor ou código dinâmico.

Casos resolvidos automaticamente incluem módulos de dados novos e módulos de apresentação com operações reconhecidas. Handlers vanilla são reconhecidos pelo catálogo de 115 comandos encontrado no Lua do PZ 42.22.2 instalado; não é uma lista de mods. O catálogo é versionado junto do carregador e não dispensa as validações do servidor. Pacotes com ações novas que definem complete() são distinguidos de ações de contexto ainda desconhecido. Chamadas como loadstring, require dinâmico, sintaxe não suportada ou reflexão ficam inconclusivas. Cópias antigas de mods que usam esses mecanismos podem passar a ser recusadas, mesmo quando a versão atual do Workshop é aceita.

OptionalClientMods-status.txt continua com o resultado por mod. OptionalClientMods-analysis.txt contém classificação, arquivo, linha, operação e relações require (até 200 detalhes por pacote; o motivo da recusa permanece no resumo). Não houve alteração do servidor, de seus mods ou de suas regras.

Testes adicionais cobrem aliases de menu/rede, variáveis sombreadas/redefinidas, funções locais, callbacks, escrita indireta, comandos vanilla, imports dinâmicos e classificação de um mod fictício novo sem cadastrar nome/hash. Também verificam que trocar sua dependência por um comando próprio de servidor gera recusa com evidência. Isso valida o analisador; a integração visual continua dependendo de uma conexão real.

### Dependência e build offline

[LuaJ](https://github.com/luaj/luaj), licença MIT: o binário 3.0.1 e a licença estão em lib, com SHA-256 fixado em build.ps1. O JAR final inclui o parser e os tipos necessários do LuaJ em org.luaj.vm2, separados do fork Kahlua usado pelo jogo. O carregador não cria um ambiente de execução LuaJ para os mods; quem executa os scripts aceitos continua sendo o motor original do PZ. Recursos de análise e o catálogo vanilla ficam em resources. O pacote de código inclui lib/resources e pode ser reconstruído offline com JDK 17+ e ZombieBuddy.


## Compilar a partir deste repositório

Requisitos: JDK 17 ou superior (`java`, `javac` e `jar` no PATH), PowerShell e uma instalação separada do ZombieBuddy. Não é necessário distribuir arquivos do jogo para compilar.

```powershell
.\build.ps1 -ZombieBuddyJar 'CAMINHO\PARA\ZombieBuddy.jar'
.\test.ps1
```

O segundo comando executa os testes do analisador com exemplos sintéticos, sem precisar instalar os mods usados nos testes de integração. O build gera `Contents/mods/OptionalClientMods/42/media/java/client/OptionalClientMods.jar`.

Para executar também os testes que leem os mods instalados:

```powershell
.\test.ps1 -CleanHotBar 'BIBLIOTECA_STEAM\steamapps\workshop\content\108600\3461263912\mods\CleanHotBar'
```

Esses testes opcionais requerem Clean HotBar e os pacotes/versionamentos usados em `tests/ModReviewTest.java` na mesma biblioteca Workshop. Eles apenas inspecionam os arquivos: não entram em servidores nem substituem a validação no jogo.

`Contents/mods` contém o carregador e o marcador de permissão do servidor. `src` contém o código Java, `resources` os catálogos da análise e `tests` os testes. Os diretórios locais build/dev/backups e os ZIPs de trabalho não fazem parte do repositório.

Créditos e licenças de dependências: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
