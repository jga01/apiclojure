(ns calorias.external
  "Integracao com APIs externas (de terceiros), via HTTP/JSON:

     - Open Food Facts   -> calorias de alimentos (kcal por 100 g)
     - API Ninjas        -> calorias gastas em atividades fisicas

   Estas sao as funcoes de fronteira que realizam efeitos colaterais
   (chamadas de rede); o restante da aplicacao permanece puro."
  (:require [org.httpkit.client :as http]
            [cheshire.core :as json]))

;; A chave da API Ninjas pode ser informada via variavel de ambiente
;; API_NINJAS_KEY; caso ausente, usa-se a chave do projeto como padrao.
(def ^:private api-ninjas-key
  (or (System/getenv "API_NINJAS_KEY")
      "a45cqB69sT6yQiJ4nfVERh6HemOiCfcZOs1wyNnE"))

(defn- get-json
  "GET que retorna o corpo JSON ja desserializado, ou nil quando a
   resposta nao e JSON valido (ex.: pagina HTML de indisponibilidade) ou
   o status nao e 200."
  [url opcoes]
  (try
    (let [{:keys [status body]} @(http/get url opcoes)]
      (when (and (= 200 status) body)
        (json/parse-string body true)))
    (catch Exception _ nil)))

(defn- tentar
  "Repete f (por recursao de cauda) ate obter resultado nao-nil ou
   esgotar as tentativas. Util para contornar indisponibilidade
   temporaria das APIs externas."
  [f tentativas]
  (let [resultado (f)]
    (if (or (some? resultado) (<= tentativas 1))
      resultado
      (recur f (dec tentativas)))))

;; --- Alimentos: Open Food Facts -------------------------------------------

(defn- buscar-kcal-100g
  "Busca no Open Food Facts e retorna as kcal por 100 g do primeiro
   produto que possua esse dado (ou nil)."
  [alimento]
  (let [dados    (get-json "https://world.openfoodfacts.org/api/v2/search"
                           {:query-params {"search_terms" alimento
                                           "fields"       "product_name,nutriments"
                                           "page_size"    20
                                           "sort_by"      "popularity"}
                            :headers {"User-Agent" "CalculadoraCalorias/1.0 (projeto-academico)"}})]
    (->> (:products dados)
         (map (comp :energy-kcal_100g :nutriments))
         (filter number?)
         first)))

(defn calorias-alimento
  "Calcula as calorias de um alimento para a quantidade (em gramas)
   informada. Retorna {:kcal-por-100g _ :calorias _} ou nil."
  [alimento quantidade-g]
  (when-let [kcal-100 (tentar #(buscar-kcal-100g alimento) 4)]
    {:kcal-por-100g kcal-100
     :calorias (Math/round (double (* kcal-100 (/ quantidade-g 100.0))))}))

;; --- Atividades fisicas: API Ninjas ---------------------------------------

(defn- buscar-atividade
  "Consulta a API Ninjas (caloriesburned) e retorna o primeiro resultado."
  [atividade peso-kg duracao-min]
  (let [peso-lbs (Math/round (* (double peso-kg) 2.20462))]
    (first (get-json "https://api.api-ninjas.com/v1/caloriesburned"
                     {:query-params {"activity" atividade
                                     "weight"   peso-lbs
                                     "duration" duracao-min}
                      :headers {"X-Api-Key" api-ninjas-key}}))))

(defn calorias-atividade
  "Calcula as calorias gastas em uma atividade fisica usando o peso do
   usuario (kg) e a duracao (min). Retorna {:nome _ :calorias _} ou nil."
  [atividade peso-kg duracao-min]
  (when-let [r (tentar #(buscar-atividade atividade peso-kg duracao-min) 4)]
    {:nome     (:name r)
     :calorias (:total_calories r)}))
