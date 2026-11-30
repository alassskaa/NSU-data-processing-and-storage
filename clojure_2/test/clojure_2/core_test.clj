(ns clojure-2.core-test
  (:require [clojure.test :refer [deftest is]]
            [clojure-2.core :refer [primes]]))

(deftest first-primes-test
  (is (= [2 3 5 7 11 13 17 19 23 29] (take 10 primes))))

(deftest thousandth-prime-test
  (is (= 7919 (nth primes 999))))

(deftest primes-below-1000-test
  (is (= 168 (count (take-while #(< % 1000) primes)))))
