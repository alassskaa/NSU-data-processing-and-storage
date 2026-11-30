(ns clojure-2.core)

(defn- sieve [n composites]
  (if-let [factors (get composites n)]
    (recur (inc' n)
           (reduce (fn [acc p] (update acc (+' n p) conj p))
                   (dissoc composites n)
                   factors))
    (lazy-seq (cons n (sieve (inc' n) (assoc composites (*' n n) [n]))))))

(def primes (sieve 2 {}))

(defn -main [& args]
  (let [n (if (empty? args) 10 (parse-long (first args)))]
    (prn (take n primes))))
