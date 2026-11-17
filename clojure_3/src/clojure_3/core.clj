(ns clojure-3.core)

(defn- take-results [futures ahead]
  (lazy-seq
   (if (seq ahead)
     (concat (deref (first futures)) (take-results (rest futures) (rest ahead)))
     (mapcat deref futures))))

(defn pfilter [pred block-size coll]
  (let [cores (.availableProcessors (Runtime/getRuntime))
        blocks (partition-all block-size coll)
        futures (map (fn [block] (future (doall (filter pred block)))) blocks)]
    (take-results futures (drop cores futures))))

(defn- prime? [n]
  (and (> n 1)
       (not-any? (fn [d] (zero? (rem n d)))
                 (range 2 (inc (int (Math/sqrt n)))))))

(defn -main [& args]
  (let [numbers (range 1000000 1300000)]
    (println "filter:")
    (time (count (filter prime? numbers)))
    (println "pfilter:")
    (time (count (pfilter prime? 1000 numbers)))
    (println "pfilter, бесконечная последовательность:")
    (time (count (take 1000 (pfilter prime? 1000 (iterate inc 1000000))))))
  (shutdown-agents))
