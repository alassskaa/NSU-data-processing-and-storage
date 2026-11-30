(ns clojure-3.core-test
  (:require [clojure.test :refer [deftest is]]
            [clojure-3.core :refer [pfilter]]))

(deftest finite-test
  (is (= (filter even? (range 10000)) (pfilter even? 100 (range 10000))))
  (is (= (filter odd? (range 10)) (pfilter odd? 3 (range 10)))))

(deftest infinite-test
  (is (= [0 2 4 6 8] (take 5 (pfilter even? 100 (range))))))

(deftest empty-test
  (is (empty? (pfilter even? 100 []))))
