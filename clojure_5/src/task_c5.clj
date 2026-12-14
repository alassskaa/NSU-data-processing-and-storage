(ns task-c5
  (:require [clojure.edn :as edn])
  (:import [java.util.concurrent CountDownLatch CyclicBarrier TimeUnit]))

(def default-settings
  {:philosophers 5
   :think-ms 1
   :dine-ms 2
   :rounds 20
   :mode :normal})

(defn- take-forks! [attempts forks philosopher]
  (dosync
    (swap! attempts inc)
    (when (every? #(nil? (:owner @%)) forks)
      (doseq [fork forks]
        (alter fork #(-> % (assoc :owner philosopher) (update :uses inc))))
      true)))

(defn- release-forks! [attempts forks]
  (dosync
    (swap! attempts inc)
    (doseq [fork forks]
      (alter fork assoc :owner nil))))

(defn- dine! [attempts polls forks philosopher dine-ms]
  (loop []
    (if (take-forks! attempts forks philosopher)
      (try
        (Thread/sleep dine-ms)
        (finally
          (release-forks! attempts forks)))
      (do
        (swap! polls inc)
        (Thread/sleep 1)
        (recur)))))

(defn- await-phase! [^CyclicBarrier barrier]
  (.await barrier 10 TimeUnit/SECONDS))

(defn- livelock-round! [attempts polls barrier left right philosopher]
  (take-forks! attempts [left] philosopher)
  (await-phase! barrier)
  (when-not (take-forks! attempts [right] philosopher)
    (swap! polls inc))
  (await-phase! barrier)
  (release-forks! attempts [left])
  (await-phase! barrier))

(defn simulate [settings]
  (let [{:keys [philosophers think-ms dine-ms rounds mode]}
        (merge default-settings settings)]
    (when-not (and (integer? philosophers) (<= 2 philosophers Integer/MAX_VALUE)
                   (every? #(and (integer? %) (<= 0 % Long/MAX_VALUE))
                           [think-ms dine-ms rounds])
                   (#{:normal :livelock} mode))
      (throw (ex-info "Invalid simulation settings" settings)))
    (let [forks (vec (repeatedly philosophers #(ref {:owner nil :uses 0})))
          ready (CountDownLatch. philosophers)
          start (promise)
          barrier (when (= mode :livelock) (CyclicBarrier. philosophers))
          workers (mapv
                   (fn [philosopher]
                     (let [left (forks philosopher)
                           right (forks (mod (inc philosopher) philosophers))
                           attempts (atom 0)
                           polls (atom 0)]
                       (future
                         (.countDown ready)
                         @start
                         (dotimes [_ rounds]
                           (Thread/sleep think-ms)
                           (if barrier
                             (livelock-round! attempts polls barrier left right philosopher)
                             (dine! attempts polls [left right] philosopher dine-ms)))
                         {:meals (if barrier 0 rounds)
                          :polls @polls
                          :attempts @attempts})))
                   (range philosophers))]
      (.await ready)
      (let [started (System/nanoTime)
            _ (deliver start true)
            results (mapv deref workers)
            elapsed-ms (/ (- (System/nanoTime) started) 1e6)
            meals (mapv :meals results)
            attempts (reduce + (map :attempts results))
            polls (reduce + (map :polls results))
            transactions (if barrier
                           (* 3 philosophers rounds)
                           (+ (* 2 (reduce + meals)) polls))]
        {:mode mode
         :philosophers philosophers
         :rounds rounds
         :elapsed-ms elapsed-ms
         :meals-per-philosopher meals
         :fork-uses (mapv #(:uses @%) forks)
         :unavailable-fork-checks polls
         :transactions transactions
         :transaction-attempts attempts
         :transaction-restarts (- attempts transactions)}))))

(defn -main [& [settings]]
  (try
    (if settings
      (prn (simulate (edn/read-string settings)))
      (doseq [mode [:normal :livelock]
              philosophers [4 5]]
        (prn (simulate {:mode mode :philosophers philosophers}))))
    (finally
      (shutdown-agents))))
