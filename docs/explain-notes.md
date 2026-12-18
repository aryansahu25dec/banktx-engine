###### ***Query***	           Without the 3 new indexes	With them	        Result

Q1 Top accounts	         538, 479, 492	                      1179, 887, 880	          Slower with the indexes, by about 1.8x

Q3 Daily totals          324, 330, 409	                      429, 312, 338	          No real difference

Q5a JOIN with OR	 40, 31, 38	                      37, 29, 30	          No difference (same indexes)

Q5b UNION	         28, 23, 25	                      26, 22, 25	          No difference



Conclusion:

* For Q1 and Q3, the three new indexes did not help. For Q1 they made the query slower.
* The likely reason is the status column. About 90% of rows are SUCCESS, so filtering on it barely narrows anything. MySQL still has to read about 90,000 index entries, and a plain table scan is cheaper than that.
* The slow part of both reports is grouping into a temporary table, which an index can't remove.
* The existing indexes (idx\_txn\_src, idx\_txn\_dst, idx\_acc\_customer) were already doing their job, so Q5 needed nothing new. This is also why the UNION is a little faster than the OR-join.
* I dropped the 3 new indexes after testing, and kept sql\\indexes.sql only as a record of the experiment.

