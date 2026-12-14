(ns task-c6
  (:require [clojure.edn :as edn]))

(def empty-map
  {:forward {},
   :backward {}})

(defn route [route-map from to price tickets-num]
  (when-not (and (number? price) (<= 0 price))
    (throw (ex-info "Dijkstra requires a non-negative ticket price" {:price price})))
  (when-not (and (integer? tickets-num) (<= 0 tickets-num))
    (throw (ex-info "Ticket count must be a non-negative integer" {:tickets tickets-num})))
  (let [tickets (ref tickets-num :validator (fn [state] (>= state 0))),
        orig-source-desc (or (get-in route-map [:forward from]) {}),
        orig-reverse-dest-desc (or (get-in route-map [:backward to]) {}),
        route-desc {:price price,
                   :tickets tickets},
        source-desc (assoc orig-source-desc to route-desc),
        reverse-dest-desc (assoc orig-reverse-dest-desc from route-desc)]
    (-> route-map
        (assoc-in [:forward from] source-desc)
        (assoc-in [:backward to] reverse-dest-desc))))

(defn make-spec1 []
  (-> empty-map
      (route "City1" "Capital"    200 5)
      (route "Capital" "City1"    250 5)
      (route "City2" "Capital"    200 5)
      (route "Capital" "City2"    250 5)
      (route "City3" "Capital"    300 3)
      (route "Capital" "City3"    400 3)
      (route "City1" "Town1_X"    50 2)
      (route "Town1_X" "City1"    150 2)
      (route "Town1_X" "TownX_2"  50 2)
      (route "TownX_2" "Town1_X"  150 2)
      (route "Town1_X" "TownX_2"  50 2)
      (route "TownX_2" "City2"    50 3)
      (route "City2" "TownX_2"    150 3)
      (route "City2" "Town2_3"    50 2)
      (route "Town2_3" "City2"    150 2)
      (route "Town2_3" "City3"    50 3)
      (route "City3" "Town2_3"    150 2)))

(def spec1 (make-spec1))

(defn- cheapest-path [route-map from to]
  (loop [queue (sorted-set [0 from])
         best {from {:price 0 :path []}}]
    (when-let [[price city :as entry] (first queue)]
      (let [queue (disj queue entry)
            current (best city)]
        (cond
          (not= price (:price current))
          (recur queue best)

          (= city to)
          current

          :else
          (let [[next-queue next-best]
                (reduce-kv
                 (fn [[queue best] destination {:keys [tickets] :as route}]
                   (let [total (+' price (:price route))
                         previous (get-in best [destination :price])]
                     (if (and (or (nil? previous) (< total previous))
                              (pos? @tickets))
                       [(conj queue [total destination])
                        (assoc best destination {:price total
                                                 :path (conj (:path current) destination)})]
                       [queue best])))
                 [queue best]
                 (get-in route-map [:forward city] {}))]
            (recur next-queue next-best)))))))

(defn book-tickets
  ([route-map from to]
   (book-tickets route-map from to (atom 0)))
  ([route-map from to attempts]
   (if (= from to)
     {:path '() :price 0}
     (dosync
       (swap! attempts inc)
       (if-let [{:keys [path price]} (cheapest-path route-map from to)]
         (do
           (doseq [[source destination] (partition 2 1 (cons from path))]
             (alter (get-in route-map [:forward source destination :tickets]) dec))
           {:path (apply list path) :price price})
         {:error :no-route})))))

(defn booking-future
  ([route-map from to init-delay loop-delay]
   (booking-future route-map from to init-delay loop-delay (atom 0) (delay nil)))
  ([route-map from to init-delay loop-delay attempts start]
   (future
     @start
     (Thread/sleep init-delay)
     (loop [bookings []]
       (Thread/sleep loop-delay)
       (let [booking (book-tickets route-map from to attempts)]
         (cond
           (:error booking) bookings
           (= from to) [booking]
           :else (recur (conj bookings booking))))))))

(defn print-bookings [name bookings]
  (println (str name ":") (count bookings) "bookings")
  (when (empty? bookings)
    (println "No itinerary with seats available."))
  (doseq [{:keys [price path]} bookings]
    (println "price:" price "path:" path)))

(def customers [["City1" "City3"] ["City1" "City2"] ["City2" "City3"]])
(def original-delays [[0 1] [100 1] [100 1]])
(def tuned-delays [[0 20] [0 20] [0 20]])

(defn simulate [delays]
  (when-not (and (vector? delays) (= (count delays) (count customers))
                 (every? #(and (vector? %) (= (count %) 2)
                               (every? (fn [ms] (and (integer? ms) (<= 0 ms Long/MAX_VALUE))) %))
                         delays))
    (throw (ex-info "Expected three [initial-ms between-bookings-ms] pairs" {:delays delays})))
  (let [route-map (make-spec1)
        counters (mapv (fn [_] (atom 0)) customers)
        start (promise)
        workers (mapv (fn [[from to] [init-delay loop-delay] attempts]
                        (booking-future route-map from to init-delay loop-delay attempts start))
                      customers delays counters)
        started (System/nanoTime)
        _ (deliver start true)
        bookings (mapv deref workers)
        transactions (+ (count customers) (reduce + (map count bookings)))
        attempts (reduce + (map deref counters))]
    {:elapsed-ms (/ (- (System/nanoTime) started) 1e6)
     :delays delays
     :bookings bookings
     :all-customers-served? (every? seq bookings)
     :transactions transactions
     :transaction-attempts attempts
     :transaction-restarts (- attempts transactions)}))

(defn run
  ([] (run tuned-delays))
  ([delays]
   (let [{:keys [bookings] :as result} (simulate delays)]
     (doseq [[[from to] tickets] (map vector customers bookings)]
       (print-bookings (str from "->" to) tickets))
     (prn (dissoc result :bookings))
     result)))

(defn -main [& [delays]]
  (try
    (if delays
      (run (edn/read-string delays))
      (do
        (run original-delays)
        (run [[0 0] [0 0] [0 0]])
        (run tuned-delays)))
    (finally
      (shutdown-agents))))
