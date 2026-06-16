(ns calorias.server
  "Back-end: API HTTP/JSON da Calculadora de Calorias.

   Recebe requisicoes do front-end, consulta as APIs externas quando
   necessario e mantem o estado em memoria (ver calorias.db)."
  (:require [org.httpkit.server :as srv]
            [cheshire.core :as json]
            [clojure.string :as str]
            [calorias.db :as db]
            [calorias.external :as ext])
  (:gen-class))

;; --- Auxiliares ------------------------------------------------------------

(defn- json-resp
  "Monta uma resposta HTTP com corpo JSON."
  [status dados]
  {:status status
   :headers {"Content-Type" "application/json; charset=utf-8"}
   :body (json/generate-string dados)})

(defn- corpo-json
  "Le e desserializa o corpo JSON da requisicao (ou nil)."
  [req]
  (when-let [b (:body req)]
    (let [texto (slurp b)]
      (when-not (str/blank? texto)
        (json/parse-string texto true)))))

(defn- decode [s]
  (java.net.URLDecoder/decode (or s "") "UTF-8"))

(defn- parse-query
  "Converte 'a=1&b=2' em {:a \"1\" :b \"2\"} (funcional, sem loops)."
  [query-string]
  (if (str/blank? query-string)
    {}
    (->> (str/split query-string #"&")
         (map #(str/split % #"=" 2))
         (map (fn [[k v]] [(keyword (decode k)) (decode v)]))
         (into {}))))

;; --- Handlers --------------------------------------------------------------

(defn- registrar-usuario [req]
  (let [{:keys [altura peso idade sexo] :as dados} (corpo-json req)]
    (if (and altura peso idade sexo)
      (json-resp 200 (db/definir-usuario!
                       (select-keys dados [:altura :peso :idade :sexo])))
      (json-resp 400 {:erro "Informe altura, peso, idade e sexo."}))))

(defn- consultar-usuario [_]
  (if-let [u (db/obter-usuario)]
    (json-resp 200 u)
    (json-resp 404 {:erro "Usuario nao cadastrado."})))

(defn- registrar-consumo [req]
  (let [{:keys [alimento data quantidade]} (corpo-json req)]
    (cond
      (nil? (db/obter-usuario))
      (json-resp 400 {:erro "Cadastre o usuario antes de registrar transacoes."})

      (not (and alimento data quantidade))
      (json-resp 400 {:erro "Informe alimento, data e quantidade (g)."})

      :else
      (if-let [info (ext/calorias-alimento alimento quantidade)]
        (json-resp 201 (db/adicionar-transacao!
                         {:tipo "consumo"
                          :descricao alimento
                          :data data
                          :quantidade quantidade
                          :calorias (:calorias info)}))
        (json-resp 502 {:erro (str "Calorias indisponiveis para o alimento: " alimento)})))))

(defn- registrar-atividade [req]
  (let [{:keys [atividade data duracao]} (corpo-json req)
        usuario (db/obter-usuario)]
    (cond
      (nil? usuario)
      (json-resp 400 {:erro "Cadastre o usuario antes (o peso e necessario)."})

      (not (and atividade data duracao))
      (json-resp 400 {:erro "Informe atividade, data e duracao (min)."})

      :else
      (if-let [info (ext/calorias-atividade atividade (:peso usuario) duracao)]
        (json-resp 201 (db/adicionar-transacao!
                         {:tipo "atividade"
                          :descricao (:nome info)
                          :data data
                          :duracao duracao
                          :calorias (:calorias info)}))
        (json-resp 502 {:erro (str "Calorias indisponiveis para a atividade: " atividade)})))))

(defn- ou-nil
  "Trata limites de periodo em branco como abertos (nil)."
  [s]
  (when-not (str/blank? s) s))

(defn- consultar-extrato [req]
  (let [{:keys [inicio fim]} (parse-query (:query-string req))
        [ini fi] [(ou-nil inicio) (ou-nil fim)]]
    (json-resp 200 {:inicio ini
                    :fim fi
                    :transacoes (db/transacoes-periodo
                                  (:transacoes @db/estado) ini fi)})))

(defn- consultar-saldo [req]
  (let [{:keys [inicio fim]} (parse-query (:query-string req))
        [ini fi] [(ou-nil inicio) (ou-nil fim)]]
    (json-resp 200 (merge {:inicio ini :fim fi}
                          (db/saldo (:transacoes @db/estado) ini fi)))))

;; --- Roteamento ------------------------------------------------------------

(defn- rota [req]
  (let [metodo (:request-method req)
        uri    (:uri req)]
    (cond
      (and (= metodo :post) (= uri "/usuario"))   (registrar-usuario req)
      (and (= metodo :get)  (= uri "/usuario"))   (consultar-usuario req)
      (and (= metodo :post) (= uri "/consumo"))   (registrar-consumo req)
      (and (= metodo :post) (= uri "/atividade")) (registrar-atividade req)
      (and (= metodo :get)  (= uri "/extrato"))   (consultar-extrato req)
      (and (= metodo :get)  (= uri "/saldo"))     (consultar-saldo req)
      :else (json-resp 404 {:erro "Rota nao encontrada."}))))

(defn- handler
  "Envolve o roteamento com tratamento de erros (ex.: falha de rede)."
  [req]
  (try
    (rota req)
    (catch Exception e
      (json-resp 500 {:erro "Erro interno." :detalhe (.getMessage e)}))))

;; --- Inicializacao ---------------------------------------------------------

(defn -main [& args]
  (let [porta (Integer/parseInt (or (first args) (System/getenv "PORT") "3000"))]
    (srv/run-server handler {:port porta})
    (println (str "API Calculadora de Calorias em http://localhost:" porta))
    (println "Endpoints: POST/GET /usuario | POST /consumo | POST /atividade | GET /extrato | GET /saldo")
    @(promise)))
