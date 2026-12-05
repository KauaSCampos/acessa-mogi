# Publicação direta de fotos no MVP

Destino único: projeto de testes `vqllpgthqkgzmfzsrkku`.

Execute o [SQL completo da publicação direta](../supabase/migrations/202611180001_direct_photo_publication.sql) no SQL Editor como `postgres`. Esse arquivo substitui a migration de mesmo número da fila automática que ainda não foi aplicada. As migrations anteriores continuam registradas. [SQL Editor de testes](https://supabase.com/dashboard/project/vqllpgthqkgzmfzsrkku/sql/new)

Envios novos usam o fluxo Android existente. O banco confere sessão, proprietário, lote, estabelecimento, objeto reservado, MIME e tamanho de 1 byte a 10 MiB. Se todo o lote estiver correto, publica, registra a contribuição no Histórico e lança 10 pontos por foto na mesma transação. A retentativa usa os mesmos IDs. A deduplicação é por envio e identidade da foto. Envios separados com IDs novos não passam por comparação de pixels. O bucket permanece privado e a leitura usa a sessão autenticada e RLS. A coluna antiga de status recebe `APPROVED` apenas para satisfazer a restrição anterior. A exibição usa `published_at`. O Android já decodifica as imagens na importação, e o banco valida os metadados técnicos registrados pelo Storage.

## Conferir as duas fotos antigas e o nome do Bunkyo

Liste os envios antigos finalizados e ainda não publicados. Confira o Google Place ID, o endereço/nome exibido no Android e a imagem em **Storage → Files → establishment-photos**. Somente prossiga com os IDs de fotos que de fato pertencem ao Bunkyo e cujos objetos estão disponíveis.

```sql
select p.id as photo_id, p.establishment_id, e.google_place_id, e.name,
       p.category_id, p.caption, p.object_path, b.submitted_at,
       o.owner_id = p.user_id::text as owner_matches,
       o.metadata->>'mimetype' as mime_type, o.metadata->>'size' as byte_size
from public.establishment_photos p
join public.photo_batches b on b.id = p.batch_id and b.submitted_at is not null
join public.establishments e on e.id = p.establishment_id
left join storage.objects o on o.bucket_id = 'establishment-photos' and o.name = p.object_path
where p.published_at is null and p.moderation_status = 'PENDING' and not p.hidden
order by b.submitted_at, p.id;
```

O servidor registra `Local Google Places` porque a função Google verifica apenas o ID. O Android recebe `displayName` e o exibe no cartão e nos detalhes, mas esse nome enviado pelo cliente não é uma prova para alterar um cadastro compartilhado. Corrija apenas a linha com os dois identificadores verificados. A consulta mantém o UUID interno, o Google Place ID e todos os relacionamentos.

```sql
update public.establishments
set name = 'Bunkyo Centro Esportivo'
where id = 'UUID_INTERNO_CONFIRMADO'::uuid
  and google_place_id = 'GOOGLE_PLACE_ID_CONFIRMADO'
  and name = 'Local Google Places'
returning id, google_place_id, name;
```

Depois, para cada foto antiga verificada, execute uma chamada abaixo no SQL Editor. Ela usa a mesma rotina de validação e contabilização dos envios novos e publica apenas o UUID informado. A repetição retorna o mesmo UUID e mantém um único crédito. Esse passo único é para dados anteriores à migration.

```sql
select public.publish_legacy_photo(
  'PHOTO_UUID_CONFIRMADO'::uuid,
  'UUID_INTERNO_CONFIRMADO'::uuid,
  'GOOGLE_PLACE_ID_CONFIRMADO'
);
```

## Teste no Moto G31

1. Instale o APK debug. Entre com uma conta do ambiente de testes e abra o Bunkyo. Anote o saldo do Perfil.
2. Tire uma foto, escolha uma categoria, toque em **Usar foto** e **Enviar**. Confira **Publicação confirmada**. Repita com uma foto diferente da galeria.
3. Volte aos detalhes e confira **Fotos do estabelecimento**. Veja o cartão do local. A capa prioriza **Entrada / Rampa** e tenta a foto seguinte em caso de falha de leitura ou decodificação.
4. Confira duas novas contribuições e +20 pontos no Perfil para dois envios de uma foto. Feche o aplicativo, abra novamente e confira a galeria, a capa e o Histórico. Valide também a leitura por outra conta autenticada.
5. Teste uma falha de rede durante o upload e tente novamente com o mesmo rascunho. Antes da publicação não há crédito. Depois da retentativa válida, confira um único lançamento.

```sql
select p.published_at, p.establishment_id, count(t.photo_id) as lancamentos,
       coalesce(sum(t.amount),0) as pontos
from public.establishment_photos p
left join public.point_transactions t on t.photo_id = p.id
where p.id = 'PHOTO_UUID'::uuid
group by p.id;
```

Aprovação, verificador e Node.js não fazem parte do envio, da publicação ou da recuperação das fotos antigas. A suíte SQL local usa Node.js apenas para executar o banco embarcado de testes.

