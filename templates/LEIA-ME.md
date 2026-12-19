# Templates

## Criar uma categoria nova (sem mexer em codigo)
Uma categoria e uma tag de itens com este caminho:

    data/golemorganizador/tags/item/categoria/<nome>.json

1. Copie `categoria_exemplo/musica.json` e edite a lista `values`
   (ids de itens `minecraft:...` e tags `#minecraft:...`; use `{"id": "...", "required": false}` para ids incertos).
2. Coloque o arquivo em UM destes lugares:
   - **no mod** (sempre funciona): `src/main/resources/data/golemorganizador/tags/item/categoria/` e recompile pelo GitHub;
   - **num data pack** do mundo: mesma pasta dentro do pack (precisa do `pack.mcmeta` da sua versao do jogo).
3. No jogo, `/reload` (data pack) ou reinicie, e confira com `/golemorganizador categorias`.

O golem descobre as categorias sozinho: nao existe lista no codigo.

## Montar uma central de exemplo
No criativo: `/golemorganizador estacao` constroi uma central completa na sua frente
(bau de cobre com itens, um bau por categoria com moldura, diversos e overflow).
`/golemorganizador kit` entrega os itens para montar a sua.

## Entender uma decisao
- Segure um item e rode `/golemorganizador testar`: mostra a nota de cada bau e qual seria escolhido.
- Agache + graveto num bau ou num golem.
- Ligue `depuracao` na config para o log do jogo registrar cada decisao.
