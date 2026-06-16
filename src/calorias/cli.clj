(ns calorias.cli
  "Front-end: cliente de linha de comando (desktop).

   Faz operacoes de entrada/saida com o usuario e se comunica com a API
   do back-end via HTTP/JSON. O menu e implementado com recursao de cauda
   (recur), sem o uso de loops imperativos."
  (:require [org.httpkit.client :as http]
            [cheshire.core :as json]
            [clojure.string :as str])
  (:gen-class))

(def ^:private base-url
  (or (System/getenv "API_URL") "http://localhost:3000"))

;; --- Comunicacao com a API -------------------------------------------------

(defn- chamar
  "Faz uma requisicao a API e retorna {:status _ :body _} com o corpo ja
   desserializado de JSON."
  [metodo caminho & [dados]]
  (let [opcoes (cond-> {:method metodo :url (str base-url caminho)}
                 dados (assoc :headers {"Content-Type" "application/json"}
                              :body (json/generate-string dados)))
        resp   @(http/request opcoes)
        corpo  (when (:body resp) (json/parse-string (:body resp) true))]
    {:status (:status resp) :body corpo}))

;; --- Entrada de dados ------------------------------------------------------

(defn- ler-texto [rotulo]
  (print rotulo) (flush)
  (str/trim (read-line)))

(defn- ler-numero [rotulo]
  (let [valor (ler-texto rotulo)]
    (try (Double/parseDouble valor)
         (catch Exception _ nil))))

(defn- hoje [] (str (java.time.LocalDate/now)))

(defn- ler-data [rotulo]
  (let [valor (ler-texto (str rotulo " [Enter = hoje " (hoje) "]: "))]
    (if (str/blank? valor) (hoje) valor)))

;; --- Saida -----------------------------------------------------------------

(defn- mostrar-erro [{:keys [status body]}]
  (println (str "  [erro " status "] " (:erro body))))

(defn- formatar-transacao [t]
  (let [sinal (if (= "consumo" (:tipo t)) "+" "-")]
    (format "  #%-3d %s  %s%-5d kcal  %-10s  %s"
            (:id t) (:data t) sinal (long (:calorias t)) (:tipo t) (:descricao t))))

;; --- Operacoes do menu -----------------------------------------------------

(defn- op-cadastrar-usuario []
  (println "\n-- Cadastrar dados pessoais --")
  (let [altura (ler-numero "Altura (m): ")
        peso   (ler-numero "Peso (kg): ")
        idade  (ler-numero "Idade: ")
        sexo   (ler-texto  "Sexo (M/F): ")
        {:keys [status body] :as r} (chamar :post "/usuario"
                                            {:altura altura :peso peso
                                             :idade idade :sexo sexo})]
    (if (= status 200)
      (println "Usuario cadastrado:" body)
      (mostrar-erro r))))

(defn- op-consultar-usuario []
  (println "\n-- Dados pessoais --")
  (let [{:keys [status body] :as r} (chamar :get "/usuario")]
    (if (= status 200)
      (println body)
      (mostrar-erro r))))

(defn- op-consumo []
  (println "\n-- Registrar consumo de alimento --")
  (let [alimento   (ler-texto  "Alimento: ")
        quantidade (ler-numero "Quantidade (g): ")
        data       (ler-data   "Data")
        {:keys [status body] :as r} (chamar :post "/consumo"
                                            {:alimento alimento
                                             :quantidade quantidade
                                             :data data})]
    (if (= status 201)
      (println (str "Registrado: +" (long (:calorias body)) " kcal ("
                    (:descricao body) ")"))
      (mostrar-erro r))))

(defn- op-atividade []
  (println "\n-- Registrar atividade fisica --")
  (let [atividade (ler-texto  "Atividade (ex.: running): ")
        duracao   (ler-numero "Duracao (min): ")
        data      (ler-data   "Data")
        {:keys [status body] :as r} (chamar :post "/atividade"
                                            {:atividade atividade
                                             :duracao duracao
                                             :data data})]
    (if (= status 201)
      (println (str "Registrado: -" (long (:calorias body)) " kcal ("
                    (:descricao body) ")"))
      (mostrar-erro r))))

(defn- op-extrato []
  (println "\n-- Extrato de transacoes --")
  (let [inicio (ler-texto "Inicio (YYYY-MM-DD, vazio = sem limite): ")
        fim    (ler-texto "Fim    (YYYY-MM-DD, vazio = sem limite): ")
        qs     (str "?inicio=" inicio "&fim=" fim)
        {:keys [status body]} (chamar :get (str "/extrato" qs))
        txs    (:transacoes body)]
    (if (= status 200)
      (if (seq txs)
        (println (str/join "\n" (map formatar-transacao txs)))
        (println "  (nenhuma transacao no periodo)"))
      (println "  Erro ao consultar extrato."))))

(defn- op-saldo []
  (println "\n-- Saldo de calorias --")
  (let [inicio (ler-texto "Inicio (YYYY-MM-DD, vazio = sem limite): ")
        fim    (ler-texto "Fim    (YYYY-MM-DD, vazio = sem limite): ")
        qs     (str "?inicio=" inicio "&fim=" fim)
        {:keys [status body]} (chamar :get (str "/saldo" qs))]
    (if (= status 200)
      (do
        (println (str "  Ganho (consumo):   +" (long (:ganho body)) " kcal"))
        (println (str "  Perda (atividade): -" (long (:perda body)) " kcal"))
        (println (str "  Saldo:              " (long (:saldo body)) " kcal")))
      (println "  Erro ao consultar saldo."))))

;; --- Menu (recursao de cauda) ----------------------------------------------

(def ^:private menu
  (str "\n=== Calculadora de Calorias ===\n"
       "1 - Cadastrar dados pessoais\n"
       "2 - Consultar dados pessoais\n"
       "3 - Registrar consumo de alimento\n"
       "4 - Registrar atividade fisica\n"
       "5 - Consultar extrato (por periodo)\n"
       "6 - Consultar saldo (por periodo)\n"
       "0 - Sair"))

(defn- executar [opcao]
  (case opcao
    "1" (op-cadastrar-usuario)
    "2" (op-consultar-usuario)
    "3" (op-consumo)
    "4" (op-atividade)
    "5" (op-extrato)
    "6" (op-saldo)
    (println "Opcao invalida.")))

(defn- ciclo
  "Laco principal por recursao de cauda: exibe o menu, executa a opcao e
   repete ate o usuario escolher sair (0)."
  []
  (println menu)
  (let [opcao (ler-texto "\nEscolha uma opcao: ")]
    (if (= "0" opcao)
      (println "Ate logo!")
      (do (executar opcao)
          (recur)))))

(defn -main [& _]
  (println (str "Conectando a API em " base-url))
  (ciclo))
