# Golem Organizador

Mod NeoForge: o golem de cobre le o conteudo dos baus, infere o "assunto" de cada um
e guarda cada item no melhor lugar. Moldura num bau define o assunto dele.

## Ordem de decisao
1. bau com moldura que combina com o item
2. bau sem moldura que ja tem o mesmo item
3. bau do mesmo assunto (categoria pelo conteudo)
4. bau com itens parecidos (mesmo tipo)
5. diversos / bau vazio (a ordem depende do item ter categoria)
6. overflow, e por fim devolve ao bau de cobre

## No jogo
`/golemorganizador ajuda` lista os comandos. O livro do mod explica tudo (clique no indice).
Veja a pasta `templates/` para criar categorias e montar uma central de exemplo.

## Compilar pelo GitHub (sem instalar nada)
1. Suba todos os arquivos para o repositorio (inclusive a pasta `.github`).
2. Aba **Actions**: o workflow "Compilar mod" roda sozinho.
3. Quando ficar verde, baixe **golem-organizador-jar** em Artifacts e coloque o `.jar` na pasta `mods`.

Se ficar vermelho, copie o texto do erro e mande para o Claude.
