package es.eriktorr
package interstellar.infrastructure.effects.syntax

import cats.effect.Ref
import cats.mtl.Stateful
import cats.{~>, Monad}

extension [F[_], A](self: Ref[F, A])
  def stateful[G[_]: Monad](using
      liftTo: F ~> G,
  ): Stateful[G, A] =
    new Stateful[G, A]:
      override def monad: Monad[G] = summon[Monad[G]]
      override def get: G[A] = liftTo(self.get)
      override def set(a: A): G[Unit] = liftTo(self.set(a))
