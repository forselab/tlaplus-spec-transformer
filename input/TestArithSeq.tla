---- MODULE TestArithSeq ----
EXTENDS Integers, Sequences

VARIABLES x, s

Init == x = 0 /\ s = <<1, 2, 3>>

Next ==
  \/ x < 5 /\ x' = x + 1 /\ s' = s
  \/ x = 5 /\ x' = x - 1 /\ s' = Tail(s)

Inv == x >= 0 /\ x <= 5

====
