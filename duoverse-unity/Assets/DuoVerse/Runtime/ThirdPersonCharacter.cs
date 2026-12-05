using UnityEngine;

namespace DuoVerse
{
    [RequireComponent(typeof(CharacterController))]
    public class ThirdPersonCharacter : MonoBehaviour
    {
        public Transform cameraTransform;
        public HumanoidBody look;
        public float walkSpeed = 1.6f, runSpeed = 4.8f, crouchSpeed = 0.9f, jumpHeight = 0.9f, turnSharpness = 12f;

        const float StandHeight = 1.75f, CrouchHeight = 1.15f;

        CharacterController body;
        float fall;
        bool crouching;

        void Awake() { body = GetComponent<CharacterController>(); }

        void Update()
        {
            if (Input.GetKeyDown(KeyCode.Space)) PlayerInput.PressJump();
            if (PlayerInput.TakeCrouch())
            {
                if (!crouching) SetCrouch(true);
                else if (CanStand()) SetCrouch(false);
            }

            Vector2 s = Vector2.ClampMagnitude(PlayerInput.Stick + new Vector2(Input.GetAxisRaw("Horizontal"), Input.GetAxisRaw("Vertical")), 1f);
            Vector3 forward = Vector3.ProjectOnPlane(cameraTransform.forward, Vector3.up).normalized;
            Vector3 wish = forward * s.y + Vector3.Cross(Vector3.up, forward) * s.x;
            float amount = Mathf.Clamp01(wish.magnitude);
            float speed = amount < 0.6f ? walkSpeed * amount / 0.6f : Mathf.Lerp(walkSpeed, runSpeed, (amount - 0.6f) / 0.4f);
            if (crouching) speed = crouchSpeed * amount;
            Vector3 move = amount > 0.05f ? wish.normalized * speed : Vector3.zero;
            if (move.sqrMagnitude > 0.01f)
                transform.rotation = Quaternion.Slerp(transform.rotation, Quaternion.LookRotation(move), 1 - Mathf.Exp(-turnSharpness * Time.deltaTime));

            if (body.isGrounded && fall < 0) fall = -2f;
            if (PlayerInput.TakeJump() && body.isGrounded)
            {
                if (crouching) { if (CanStand()) SetCrouch(false); }
                else fall = Mathf.Sqrt(-2f * Physics.gravity.y * jumpHeight);
            }
            fall += Physics.gravity.y * Time.deltaTime;
            body.Move((move + Vector3.up * fall) * Time.deltaTime);

            if (look != null)
            {
                look.speed = move.magnitude;
                look.grounded = body.isGrounded || fall > -3f && fall < 0;
                look.crouching = crouching;
            }
        }

        bool CanStand()
        {
            Vector3 from = transform.position + Vector3.up * (CrouchHeight - body.radius);
            return !Physics.SphereCast(from, body.radius * 0.9f, Vector3.up, out _, StandHeight - CrouchHeight, ~0, QueryTriggerInteraction.Ignore);
        }

        void SetCrouch(bool value)
        {
            crouching = value;
            body.height = value ? CrouchHeight : StandHeight;
            body.center = new Vector3(0, body.height / 2 + 0.02f, 0);
        }

        /// <summary>Called when getting on or off a vehicle.</summary>
        public void SetRiding(bool value)
        {
            if (value) { SetCrouch(false); fall = 0; }
            if (look == null) return;
            look.riding = value;
            look.speed = 0;
            look.grounded = true;
            look.crouching = false;
        }
    }
}
