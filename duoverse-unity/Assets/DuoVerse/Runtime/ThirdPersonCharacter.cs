using UnityEngine;

namespace DuoVerse
{
    [RequireComponent(typeof(CharacterController))]
    public class ThirdPersonCharacter : MonoBehaviour
    {
        public Transform cameraTransform;
        public Animator animator;
        public float walkSpeed = 1.6f, runSpeed = 4.5f, jumpHeight = 0.9f, turnSharpness = 12f;

        CharacterController body;
        float fall;

        void Awake() { body = GetComponent<CharacterController>(); }

        void Update()
        {
            Vector2 s = PlayerInput.Stick;
            Vector3 forward = Vector3.ProjectOnPlane(cameraTransform.forward, Vector3.up).normalized;
            Vector3 wish = forward * s.y + Vector3.Cross(Vector3.up, forward) * s.x;
            float amount = Mathf.Clamp01(wish.magnitude);
            float speed = amount < 0.6f ? walkSpeed * amount / 0.6f : Mathf.Lerp(walkSpeed, runSpeed, (amount - 0.6f) / 0.4f);
            Vector3 move = amount > 0.05f ? wish.normalized * speed : Vector3.zero;
            if (move.sqrMagnitude > 0.01f)
                transform.rotation = Quaternion.Slerp(transform.rotation, Quaternion.LookRotation(move), 1 - Mathf.Exp(-turnSharpness * Time.deltaTime));

            if (body.isGrounded && fall < 0) fall = -2f;
            if (PlayerInput.TakeJump() && body.isGrounded) fall = Mathf.Sqrt(-2f * Physics.gravity.y * jumpHeight);
            fall += Physics.gravity.y * Time.deltaTime;
            body.Move((move + Vector3.up * fall) * Time.deltaTime);

            if (animator != null)
            {
                animator.SetFloat("Speed", move.magnitude);
                animator.SetBool("Grounded", body.isGrounded);
            }
        }
    }
}
