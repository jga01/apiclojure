(ns calorias.db
  "Base de dados em memoria.

   O estado da aplicacao e mantido em um unico atom (gerenciamento de
   estado). As transacoes sao representadas por mapas (hash-map) e
   armazenadas em uma lista (vetor). Toda consulta/derivacao e feita por
   funcoes puras sobre esse estado.")

;; ---------------------------------------------------------------------------
;; Estado (atom) -> {:usuario <mapa-ou-nil> :transacoes (<mapa> <mapa> ...)}
;; As transacoes (mapas) sao armazenadas em uma lista (list).
;; ---------------------------------------------------------------------------

(def estado
  (atom {:usuario nil
         :transacoes (list)}))

;; --- Usuario ---------------------------------------------------------------

(defn definir-usuario!
  "Registra/atualiza os dados pessoais do usuario. Retorna o usuario salvo."
  [dados]
  (:usuario (swap! estado assoc :usuario dados)))

(defn obter-usuario
  "Retorna o mapa de dados do usuario (ou nil se nao cadastrado)."
  []
  (:usuario @estado))

;; --- Transacoes ------------------------------------------------------------

(defn- proximo-id
  "Id sequencial puro: derivado da quantidade de transacoes ja registradas."
  [transacoes]
  (inc (count transacoes)))

(defn adicionar-transacao!
  "Acrescenta uma transacao (mapa) a lista, atribuindo um id. Retorna-a."
  [transacao]
  (let [com-id (assoc transacao :id (proximo-id (:transacoes @estado)))]
    (swap! estado update :transacoes conj com-id)
    com-id))

;; --- Consultas (funcoes puras) ---------------------------------------------

(defn no-periodo?
  "Predicado: a transacao esta dentro de [inicio fim]? Datas no formato
   ISO (YYYY-MM-DD) sao comparadas lexicograficamente. Limites nil sao
   tratados como abertos."
  [inicio fim transacao]
  (let [data (:data transacao)]
    (and (or (nil? inicio) (>= (compare data inicio) 0))
         (or (nil? fim)    (<= (compare data fim) 0)))))

(defn transacoes-periodo
  "Extrato: transacoes cuja data cai no periodo informado, em ordem
   cronologica de registro (a lista guarda a mais recente primeiro)."
  [transacoes inicio fim]
  (->> transacoes
       (filter (partial no-periodo? inicio fim))
       (sort-by :id)))

(defn- somar-calorias
  "Soma as calorias das transacoes de um determinado tipo."
  [tipo transacoes]
  (->> transacoes
       (filter #(= tipo (:tipo %)))
       (map :calorias)
       (reduce + 0)))

(defn saldo
  "Saldo calorico do periodo: ganho (consumo) - perda (atividade)."
  [transacoes inicio fim]
  (let [no-periodo (transacoes-periodo transacoes inicio fim)
        ganho (somar-calorias "consumo" no-periodo)
        perda (somar-calorias "atividade" no-periodo)]
    {:ganho ganho
     :perda perda
     :saldo (- ganho perda)}))
