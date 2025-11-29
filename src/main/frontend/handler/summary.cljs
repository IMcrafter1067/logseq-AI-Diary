(ns frontend.handler.summary
  (:require [frontend.db.model :as db-model]
            [frontend.handler.command-palette :as command-palette]
            [frontend.handler.page :as page-handler]
            [frontend.handler.route :as route-handler]
            [frontend.date :as date]
            [frontend.util :as util]
            [cljs-time.core :as t]
            [cljs-time.coerce :as tc]
            [clojure.string :as string]
            [lambdaisland.glogi :as log]
            [frontend.state :as state]
            [frontend.handler.notification :as notification]
            [frontend.modules.outliner.op :as outliner-op]
            [frontend.modules.outliner.ui :as ui-outliner-tx]
            [promesa.core :as p]))

(defn- get-date-content
  "Returns a sequence of block contents for a given date (journal page name)"
  [date-str]
  (let [page (db-model/get-page-by-name date-str)]
    (if page
      (let [blocks (db-model/get-page-blocks (:db/id page))]
        (->> blocks
             (map :block/content)
             (remove string/blank?)))
      [])))

(defn- create-summary-page!
  [title content-blocks]
  (p/let [page-ret (page-handler/<create! title {:redirect? true})]
    (when page-ret
      (let [blocks (map (fn [content]
                          {:block/content content})
                        content-blocks)]
        (ui-outliner-tx/transact!
         {:outliner-op :insert-blocks}
         (outliner-op/insert-blocks! blocks page-ret {:sibling? false}))))))

(defn- generate-daily-summary
  []
  (let [today (date/today)
        summary-title (str "Summary/" today)
        content (get-date-content today)]
    (if (seq content)
      (create-summary-page! summary-title content)
      (notification/show! (str "No journal content found for " today) :warning))))

(defn- generate-weekly-summary
  []
  (let [today-ms (util/time-ms)
        today-date (tc/from-long today-ms)
        days (range 7)
        dates (map #(t/minus today-date (t/days %)) days)
        date-strs (map date/journal-name dates)
        summary-title (str "Summary/Weekly " (first date-strs))
        content (mapcat (fn [d]
                          (let [c (get-date-content d)]
                            (if (seq c)
                              (cons (str "## " d) c)
                              [])))
                        date-strs)]
    (if (seq content)
      (create-summary-page! summary-title content)
      (notification/show! "No content found for the past week" :warning))))

(defn register-commands
  []
  (command-palette/register
   {:id :summary/daily
    :desc "Generate Daily Summary"
    :action generate-daily-summary})
  (command-palette/register
   {:id :summary/weekly
    :desc "Generate Weekly Summary"
    :action generate-weekly-summary}))
